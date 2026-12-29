package tv.receivarr.app.ui

import tv.receivarr.app.core.player.isOnScreen
import tv.receivarr.app.core.ui.pageFade
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.launch
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.model.state
import tv.receivarr.app.ui.Page
import tv.receivarr.app.ui.account.AccountScreen
import tv.receivarr.app.ui.components.CLOCK_GROUND
import tv.receivarr.app.ui.components.Clock
import tv.receivarr.app.ui.components.SIDEBAR_COLLAPSED
import tv.receivarr.app.ui.components.Sidebar
import tv.receivarr.app.ui.details.ProgrammeDialog
import tv.receivarr.app.ui.details.RecordActions
import tv.receivarr.app.ui.dialogs.AboutDialog
import tv.receivarr.app.ui.explore.ExploreScreen
import tv.receivarr.app.ui.guide.GuideScreen
import tv.receivarr.app.ui.home.HomeScreen
import tv.receivarr.app.ui.recordings.RecordingsScreen
import tv.receivarr.app.ui.search.SearchScreen
import tv.receivarr.app.ui.settings.SettingsScreen
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * Signed in: the sidebar and the current page, with the full-screen players as
 * a layer above them. Back: menu → page; page → menu (Home → "leave the app?").
 */
@Composable
internal fun MainScreen() {
    val container = appContainer
    val session by container.session.session.collectAsState()
    val config by container.session.config.collectAsState()
    val scope = rememberCoroutineScope()
    // The page survives the activity being rebuilt (a language change lands back on Settings).
    var savedPage by rememberSaveable { mutableStateOf(Page.HOME) }
    val nav = remember { Nav(scope).also { it.page = savedPage } }
    LaunchedEffect(nav.page) { savedPage = nav.page }
    val page = nav.page
    val players = rememberPlayers()
    val focusManager = LocalFocusManager.current
    nav.moveRight = { focusManager.moveFocus(FocusDirection.Right) }
    // Recordings: whenever this login may see them (through the companion or, in Dispatcharr
    // mode, Dispatcharr's own recordings API).
    val recAccess by container.recordings.access.collectAsState()
    LaunchedEffect(session, config) { container.recordings.refresh() }
    val pages = remember(recAccess) {
        Page.entries.filter { it != Page.RECORDINGS || recAccess != DvrAccess.NONE }
    }
    // A page that went away (no recordings access any more): Home, so the menu has its item.
    LaunchedEffect(pages) { if (page !in pages && page != Page.ACCOUNT && page != Page.SETTINGS) nav.show(Page.HOME) }
    var details by remember { mutableStateOf<Airing?>(null) }
    var aboutOpen by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }

    // App start counts as entering Home, so the sidebar starts collapsed.
    LaunchedEffect(Unit) { nav.enterPage() }

    // Back: page → sidebar (any page) → Home → leave the app (with a confirm).
    BackHandler(enabled = !players.anyOpen && !confirmExit) {
        when {
            !nav.inSidebar -> nav.toSidebar(open = true)
            page != Page.HOME -> {
                nav.show(Page.HOME)
                nav.enterPage()
            }
            else -> confirmExit = true
        }
    }

    Box(
        Modifier.fillMaxSize().focusProperties { canFocus = !players.anyOpen }.focusKeeper(nav, active = !players.anyOpen),
    ) {
        PageHost(nav) { p, entry ->
            val onPlay: (Channel, List<Channel>) -> Unit = players::play
            val onDetails: (Airing) -> Unit = { details = it }
            when (p) {
                Page.HOME -> HomeScreen(onPlay, onDetails, entry)
                Page.GUIDE -> GuideScreen(onPlay = onPlay, onDetails = onDetails, entry = entry)
                Page.EXPLORE -> ExploreScreen(onPlay, onDetails, entry)
                Page.SEARCH -> SearchScreen(onPlay, onDetails, entry)
                Page.RECORDINGS -> RecordingsScreen(onPlay = onPlay, onPlayRecording = { players.recording = it }, entry = entry)
                Page.SETTINGS -> SettingsScreen(entry = entry, onAbout = { aboutOpen = true })
                Page.ACCOUNT -> AccountScreen(entry = entry)
            }
        }
        MainSidebar(nav, pages)
    }

    if (confirmExit) ExitDialog(onStay = { confirmExit = false; nav.enterPage() })
    if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })
    PasswordWarning()
    val warned by container.session.passwordWarning.collectAsState()
    val news by container.whatsNew.open.collectAsState()
    WhatsNewDialog(hidden = players.liveOpen || warned)
    UpdateOffer(hidden = players.liveOpen || warned || news)

    details?.let { a ->
        val playing by container.playback.state.collectAsState()
        val screens by container.multiview.state.collectAsState()
        ProgrammeDialog(
            airing = a,
            // Playing behind the pages only while the player is up.
            watching = players.liveOpen && isOnScreen(a, playing, screens, System.currentTimeMillis()),
            catchup = config.catchup,
            onWatch = {
                details = null
                players.play(a.channel)
            },
            onReplay = { offset ->
                details = null
                players.replay(a, offset)
            },
            onDismiss = { details = null },
            extraActions = { RecordActions(a, a.state(System.currentTimeMillis(), config.catchup)) },
        )
    }

    ConflictPrompt(watching = players.liveOpen) {
        if (players.liveOpen) { players.closeLive(); nav.enterPage() }
    }
    PinPrompt(onNothingPlaying = { players.closeLive(); nav.enterPage() })
    PlayerLayer(players, onClosed = nav::enterPage)
}

/** The current page beside the sidebar, cross-fading between pages. */
@Composable
private fun PageHost(nav: Nav, content: @Composable (Page, FocusRequester) -> Unit) {
    val scope = rememberCoroutineScope()
    val holder = rememberSaveableStateHolder()
    Box(
        Modifier.fillMaxSize().padding(start = SIDEBAR_COLLAPSED.px)
            .onFocusChanged { nav.inPage = it.hasFocus }
            // Left at the page's edge opens the menu on the current page's item.
            .focusProperties {
                onExit = {
                    if (requestedFocusDirection == FocusDirection.Left) {
                        cancelFocusChange()
                        scope.launch { nav.toSidebar() }
                    }
                }
            }
            .focusGroup(),
    ) {
        AnimatedContent(nav.page, transitionSpec = { pageFade() }, label = "page") { p ->
            holder.SaveableStateProvider(p.name) {
                val entry = nav.entry(p)
                // The page's own group: it remembers the item last focused in it (else its first item).
                Box(Modifier.fillMaxSize().focusRequester(nav.group(p)).focusRestorer(entry).focusGroup()) {
                    content(p, entry)
                    // Home has no title row, so it gets the clock in its corner: the time itself where the title rows have it, the ground around it.
                    if (p == Page.HOME) Clock(Modifier.align(Alignment.TopEnd).padding(top = 27.px, end = (48 - CLOCK_GROUND).px), backed = true)
                }
            }
        }
    }
}

/** The sidebar, fed with what it shows: whether anything is recording. */
@Composable
private fun MainSidebar(nav: Nav, pages: List<Page>) {
    val container = appContainer
    val recordings by container.recordings.data.collectAsState()
    val storage = recordings.storage
    Sidebar(
        recordingsDot = when {
            storage?.full == true || recordings.recordings.any { it.status == RecordingStatus.RECORDING } -> Theme.colors.danger
            storage?.nearlyFull == true -> Theme.colors.warning
            else -> null
        },
        current = nav.page,
        pages = pages,
        currentItem = nav.sidebarItem,
        // Picking a page shows it but keeps focus on the menu item; Right enters it.
        onSelect = nav::show,
        username = container.session.credentials?.username.orEmpty(),
        showAccount = container.session.servers?.simple != true,
        onRight = nav::enterPage,
        openRequests = nav.openRequests,
        modifier = Modifier.focusRequester(nav.sidebar).onFocusChanged { nav.inSidebar = it.hasFocus },
    )
}
