package tv.receivarr.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import tv.receivarr.app.R
import tv.receivarr.app.ui.Page
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

const val SIDEBAR_COLLAPSED = 100
private const val SIDEBAR_EXPANDED = 400

/**
 * Navigation drawer in the Google TV manner: a slim rail of icons, usable as is.
 * Entering it from the page lands on the current page's item ([currentItem]) and
 * keeps it collapsed; Left again expands it over the page, with labels. Right
 * goes back to the page ([onRight]); leaving collapses it.
 */
@Composable
fun Sidebar(
    current: Page,
    pages: List<Page>,
    currentItem: FocusRequester,
    onSelect: (Page) -> Unit,
    username: String,
    modifier: Modifier = Modifier,
    onRight: () -> Unit = {},
    /** A dot on Recordings: red while recording or when the storage is full, yellow when nearly full. */
    recordingsDot: Color? = null,
    /** Bumped to open the bar (Back from a page). */
    openRequests: Int = 0,
    /** Simple mode has no account page. */
    showAccount: Boolean = true,
) {
    val c = Theme.colors
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(openRequests) { if (openRequests > 0) open = true }
    val width by animateDpAsState(if (open) SIDEBAR_EXPANDED.px else SIDEBAR_COLLAPSED.px, motion(), label = "sidebar")
    // Picking anything in the open bar closes it (Left opens it again).
    fun pick(action: () -> Unit): () -> Unit = { open = false; action() }

    Box(modifier.fillMaxHeight()) {
        // Scrim over the page while open.
        AnimatedVisibility(open, enter = fadeIn(motion()), exit = fadeOut(motion())) {
            Box(Modifier.width(1100.px).fillMaxHeight().background(Brush.horizontalGradient(listOf(c.bg, c.bg.copy(alpha = 0.85f), Color.Transparent))))
        }
        Column(
            Modifier
                .width(width)
                .fillMaxHeight()
                .background(if (open) c.surface else Color.Transparent) // closed: the app ground shows through
                .onFocusChanged { if (!it.hasFocus) open = false }
                .onPreviewKeyEvent {
                    when (it.key) {
                        Key.DirectionLeft -> { if (it.type == KeyEventType.KeyDown) open = true; true }
                        // Right on the open bar only closes it (focus stays); Right again enters the page.
                        Key.DirectionRight -> {
                            if (it.type == KeyEventType.KeyDown) { if (open) open = false else onRight() }
                            true
                        }
                        else -> false
                    }
                }
                .focusGroup()
                .padding(vertical = 27.px, horizontal = 14.px),
        ) {
            // The logo, and the app's name beside it while the bar is open.
            Row(Modifier.padding(start = 4.px), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
                LogoMark(64) // centred in the closed bar (100 wide)
                if (open) Text(stringResource(R.string.app_name), style = Theme.type.h2, color = c.text, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(8.px)) {
                pages.filter { it != Page.SETTINGS && it != Page.ACCOUNT }.forEachIndexed { i, page ->
                    NavItem(
                        page.icon, stringResource(page.label), page == current, open, pick { onSelect(page) },
                        if (page == current) Modifier.focusRequester(currentItem) else Modifier,
                        first = i == 0,
                        dot = recordingsDot.takeIf { page == Page.RECORDINGS },
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(8.px)) {
                if (showAccount) NavItem(
                    Icons.Outlined.AccountCircle, username, current == Page.ACCOUNT, open, pick { onSelect(Page.ACCOUNT) },
                    if (current == Page.ACCOUNT) Modifier.focusRequester(currentItem) else Modifier,
                )
                NavItem(
                    Page.SETTINGS.icon, stringResource(Page.SETTINGS.label), current == Page.SETTINGS, open, pick { onSelect(Page.SETTINGS) },
                    if (current == Page.SETTINGS) Modifier.focusRequester(currentItem) else Modifier,
                    last = true,
                )
            }
        }
    }
}


/** One drawer entry: icon always, label only while the drawer is open. */
@Composable
private fun NavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** A small dot on the icon, in this colour (e.g. red: something recording). */
    dot: Color? = null,
    first: Boolean = false,
    last: Boolean = false,
) {
    val c = Theme.colors
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(64.px)
            // Up/Down never leave the menu.
            .focusProperties {
                if (first) up = FocusRequester.Cancel
                if (last) down = FocusRequester.Cancel
            },
        shape = ClickableSurfaceDefaults.shape(Radii.pill),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) c.accentSoft else Color.Transparent,
            focusedContainerColor = FOCUS_FILL,
            contentColor = if (selected) c.accent else c.textDim,
            focusedContentColor = FOCUS_CONTENT,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 22.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(22.px),
        ) {
            Box {
                Icon(icon, null, Modifier.size(30.px))
                if (dot != null) {
                    Box(Modifier.align(Alignment.TopEnd).offset(x = 4.px, y = (-2).px).size(11.px).clip(CircleShape).background(dot))
                }
            }
            AnimatedVisibility(open, enter = fadeIn(motion()) + expandHorizontally(motion()), exit = fadeOut(motion()) + shrinkHorizontally(motion())) {
                Text(label, style = Theme.type.body, maxLines = 1, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}
