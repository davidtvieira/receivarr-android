package tv.receivarr.app.ui

import tv.receivarr.core.R as CoreR
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tv.receivarr.app.ui.Page

/** The sidebar's pages, in order. Recordings is shown only with DVR access. */
enum class Page(@StringRes val label: Int, val icon: ImageVector) {
    HOME(CoreR.string.nav_home, Icons.Outlined.Home),
    EXPLORE(CoreR.string.nav_explore, Icons.Outlined.Explore),
    GUIDE(CoreR.string.nav_guide, Icons.Outlined.CalendarMonth),
    SEARCH(CoreR.string.nav_search, Icons.Outlined.Search),
    RECORDINGS(CoreR.string.nav_recordings, Icons.Outlined.RadioButtonChecked),
    SETTINGS(CoreR.string.nav_settings, Icons.Outlined.Settings),
    /** Reached from the account entry at the bottom. */
    ACCOUNT(CoreR.string.nav_account, Icons.Outlined.Settings),
}

/**
 * The remote's two zones, the sidebar and the page, and every move between them. One place
 * owns them, so a move can't fight another:
 *
 * - Each page has its own focus group ([group]) and first item ([entry]). The group remembers
 *   the item last focused in it, so going back into a page lands where the viewer left it; if
 *   that item is gone (scrolled away, deleted) the page's first item takes it instead. A page
 *   that's fading out has different requesters, so it can never take the focus.
 * - Only one focus move runs at a time ([job]): a new one (or going back to the sidebar)
 *   cancels the one still waiting for a slow page, so nothing pulls the focus back later.
 * - Every move has a fallback, so the remote is never left with nothing to move: page group →
 *   page's first item → whatever lies to the right; current menu item → the menu's first item.
 */
@Stable
class Nav(private val scope: CoroutineScope) {
    var page by mutableStateOf(Page.HOME)
    /** Focus is in the sidebar / in the page (both false while a dialog or the player has it). */
    var inSidebar by mutableStateOf(false)
    var inPage by mutableStateOf(false)

    /** The current page's sidebar item, and the sidebar itself (its first item) when that's missing. */
    val sidebarItem = FocusRequester()
    val sidebar = FocusRequester()

    private val groups = Page.entries.associateWith { FocusRequester() }
    private val entries = Page.entries.associateWith { FocusRequester() }
    fun group(p: Page): FocusRequester = groups.getValue(p)
    fun entry(p: Page): FocusRequester = entries.getValue(p)

    /** Last resort for entering a page: a plain Right from where the focus is. Set by the UI. */
    var moveRight: () -> Boolean = { false }

    private var job: Job? = null

    /** Shows [p] (focus stays on the menu; Right enters it). */
    fun show(p: Page) {
        if (p == page) return
        job?.cancel()
        page = p
    }

    /** Into the current page: where the viewer left it, else its first item; waits while it loads (up to 4 s). */
    fun enterPage() {
        job?.cancel()
        job = scope.launch {
            val p = page
            repeat(ENTER_TRIES) {
                if (inPage) return@launch
                if (focus(group(p)) || focus(entry(p))) return@launch
                delay(ENTER_RETRY_MS)
            }
            // Nothing in the page took it (still empty?): let the focus search find anything on the right.
            if (!inPage) moveRight()
        }
    }

    /** Bumped to ask the sidebar to open (Back from a page: the menu shows, as with Left). */
    var openRequests by mutableIntStateOf(0)
        private set

    /** To the sidebar, on the current page's item. Cancels any move still waiting. */
    fun toSidebar(open: Boolean = false) {
        job?.cancel()
        if (open) openRequests++
        // Until the menu really holds the focus (a page still settling can take it back).
        job = scope.launch {
            repeat(ENTER_TRIES) {
                if (inSidebar) return@launch
                if (!focus(sidebarItem)) focus(sidebar)
                delay(ENTER_RETRY_MS)
            }
        }
    }

    /** Focus went nowhere (its item was removed): back into the page if there is one, else the menu. */
    fun recover() {
        if (inSidebar || inPage) return
        job?.cancel()
        job = scope.launch {
            if (focus(group(page)) || focus(entry(page))) return@launch
            toSidebar()
        }
    }

    private fun focus(r: FocusRequester): Boolean = runCatching { r.requestFocus() }.getOrDefault(false)

    private companion object {
        const val ENTER_TRIES = 50
        const val ENTER_RETRY_MS = 80L
    }
}

/**
 * Fallback for focus that went nowhere (the focused thing was removed: a row deleted, a
 * screen closed): after a moment with nothing focused, [Nav.recover] puts it back in the page
 * (or the menu), so the remote always has something to move. Dialogs and menus are their own
 * windows and don't count as losing it.
 */
@Composable
internal fun Modifier.focusKeeper(nav: Nav, active: Boolean): Modifier {
    var focused by remember { mutableStateOf(true) }
    // Not while a player is on top: it holds the focus itself.
    LaunchedEffect(focused, active) {
        if (focused || !active) return@LaunchedEffect
        delay(FOCUS_LOST_MS) // a screen hands focus on by itself within this
        nav.recover()
    }
    return onFocusChanged { focused = it.hasFocus }
}

private const val FOCUS_LOST_MS = 700L
