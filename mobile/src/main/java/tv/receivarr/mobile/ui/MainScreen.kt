package tv.receivarr.mobile.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ModalBottomSheet
import tv.receivarr.mobile.R
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.remember
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.AccountCircle
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.layout.add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.ui.unit.dp
import tv.receivarr.app.core.model.RecordingStatus
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import tv.receivarr.app.core.player.RecordingToPlay
import tv.receivarr.core.R as CoreR
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.core.ui.pageFade
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.DvrAccess

/** The bottom menu's pages, in order. */
enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    HOME(CoreR.string.nav_home, Icons.Outlined.Home),
    EXPLORE(CoreR.string.nav_explore, Icons.Outlined.Explore),
    SEARCH(CoreR.string.nav_search, Icons.Outlined.Search),
    GUIDE(CoreR.string.nav_guide, Icons.Outlined.CalendarMonth),
}

/** What the space above the bottom menu shows. */
private enum class Over { PAGES, RECORDINGS, ACCOUNT, SETTINGS }

/**
 * The signed-in app: its pages side by side over the bottom menu (swipe or tap), and under More
 * the ones opened less often. Back returns to Home first.
 */
@Composable
fun MainScreen(container: CoreContainer, onPlay: (Channel, List<Channel>) -> Unit, onPlayRecording: (RecordingToPlay) -> Unit) {
    val access by container.recordings.access.collectAsStateWithLifecycle()
    // What More opened, over the menu's pages.
    var opened by rememberSaveable { mutableStateOf(Over.PAGES) }
    var more by remember { mutableStateOf(false) }
    // Recordings only for an account that may see them.
    val mayRecord = access != DvrAccess.NONE
    val over = if (opened == Over.RECORDINGS && !mayRecord) Over.PAGES else opened
    val tabs = Tab.entries
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()
    fun show(t: Tab) { scope.launch { pager.animateScrollToPage(tabs.indexOf(t), animationSpec = motion()) } }
    val tab = tabs.getOrElse(pager.targetPage) { Tab.HOME }
    val saved = rememberSaveableStateHolder()
    val recordings by container.recordings.data.collectAsStateWithLifecycle()
    val storage = recordings.storage
    val dot = when {
        storage?.full == true || recordings.recordings.any { it.status == RecordingStatus.RECORDING } -> Theme.colors.danger
        storage?.nearlyFull == true -> Theme.colors.warning
        else -> null
    }
    BackHandler(over != Over.PAGES || tab != Tab.HOME) {
        if (over != Over.PAGES) opened = Over.PAGES else show(Tab.HOME)
    }

    if (more) MoreSheet(
        recordings = mayRecord, account = container.session.servers?.simple != true, dot = dot,
        onPick = { more = false; opened = it }, onDismiss = { more = false },
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            // Drawn in from the edges, the items closer together.
            NavigationBar(windowInsets = NavigationBarDefaults.windowInsets.add(WindowInsets(left = 20.dp, right = 20.dp))) {
                for (t in tabs) {
                    NavigationBarItem(
                        selected = t == tab && over == Over.PAGES,
                        onClick = { opened = Over.PAGES; show(t) },
                        icon = { Icon(t.icon, null) },
                        label = { MenuLabel(t.label) },
                    )
                }
                // A list of one's own has no account: with no recordings either, More would hold only Settings.
                val simple = container.session.servers?.simple == true
                if (simple && !mayRecord) NavigationBarItem(
                    selected = over == Over.SETTINGS,
                    onClick = { opened = Over.SETTINGS },
                    icon = { Icon(Icons.Outlined.Settings, null) },
                    label = { MenuLabel(CoreR.string.nav_settings) },
                ) else NavigationBarItem(
                    selected = over != Over.PAGES,
                    onClick = { more = true },
                    // A recording running or the space running out shows without opening it.
                    icon = { BadgedBox({ if (mayRecord && dot != null) Badge(containerColor = dot) }) { Icon(Icons.Outlined.MoreHoriz, null) } },
                    label = { MenuLabel(R.string.nav_more) },
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            // What More opens fades in over the menu's pages, and out again.
            AnimatedContent(over, transitionSpec = { pageFade() }, label = "over") { shown ->
            when (shown) {
            Over.RECORDINGS -> RecordingsScreen(container, onPlay, onPlayRecording, onBack = { opened = Over.PAGES })
            Over.ACCOUNT -> AccountScreen(container, onBack = { opened = Over.PAGES })
            Over.SETTINGS -> SettingsScreen(container, onBack = { opened = Over.PAGES })
            Over.PAGES -> saved.SaveableStateProvider("pages") {
                HorizontalPager(pager, Modifier.fillMaxSize(), key = { tabs.getOrElse(it) { _ -> Tab.HOME } }, verticalAlignment = Alignment.Top) { page ->
                    when (tabs.getOrElse(page) { Tab.HOME }) {
                        Tab.HOME -> HomeScreen(container, onPlay)
                        Tab.GUIDE -> GuideScreen(container, onPlay)
                        Tab.EXPLORE -> ExploreScreen(container, onPlay)
                        // The keyboard only once the page has come to rest, not while swiping past.
                        Tab.SEARCH -> SearchScreen(container, onPlay, active = pager.settledPage == page)
                    }
                }
            }
            }
            }
        }
    }
}

/** What More holds, on a sheet from the bottom edge of the screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoreSheet(recordings: Boolean, account: Boolean, dot: Color?, onPick: (Over) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss, containerColor = Theme.colors.surface) {
        @Composable
        fun Item(label: Int, icon: ImageVector, page: Over, badge: Color? = null) = ListItem(
            headlineContent = { Text(stringResource(label)) },
            leadingContent = { BadgedBox({ if (badge != null) Badge(containerColor = badge) }) { Icon(icon, null) } },
            modifier = Modifier.clickable { onPick(page) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        if (recordings) Item(CoreR.string.nav_recordings, Icons.Outlined.RadioButtonChecked, Over.RECORDINGS, dot)
        // A list of one's own has no account.
        if (account) Item(CoreR.string.nav_account, Icons.Outlined.AccountCircle, Over.ACCOUNT)
        Item(CoreR.string.nav_settings, Icons.Outlined.Settings, Over.SETTINGS)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MenuLabel(label: Int) = Text(stringResource(label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
