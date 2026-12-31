package tv.receivarr.app.ui.player

import androidx.compose.ui.unit.Dp
import tv.receivarr.app.core.player.icon
import androidx.compose.material.icons.automirrored.outlined.List
import tv.receivarr.app.core.player.stepInside
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.SwapHoriz
import tv.receivarr.app.core.player.stepLabel
import tv.receivarr.app.core.ui.ButtonKind
import tv.receivarr.app.core.ui.PillButton
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.filled.Star
import tv.receivarr.app.core.player.label
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.player.MvLayout
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.components.ActionMenu
import tv.receivarr.app.core.ui.RoundButton
import tv.receivarr.app.ui.components.MenuAction
import tv.receivarr.app.ui.theme.px

/**
 * The full view's bottom line: playback in the exact middle (back and forward by [stepSec] on
 * catch-up) and everything else at the right.
 */
@Composable
internal fun PlayerControls(
    modifier: Modifier,
    channel: Channel,
    programme: Programme?,
    /** Behind live: the way back shows. At live only the badge above says so. */
    behind: Boolean,
    paused: Boolean,
    canRewind: Boolean,
    stepSec: Int,
    playButton: FocusRequester,
    onPictureSize: () -> Unit,
    onOpenTracks: (() -> Unit)?,
    layout: MvLayout,
    onLayout: (MvLayout) -> Unit,
    onMenu: (Boolean) -> Unit,
    /** One of Multiview's other screens: there is no playback to steer, only its channel to change. */
    extra: Boolean = false,
    onChannels: (() -> Unit)? = null,
) {
    val playback = appContainer.playback
    val app = appContainer
    val userData by app.user.data.collectAsState()
    val favourite = channel.id in userData.profile.favs
    Row(modifier.height(76.px), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            // Pressed, it goes away: the focus moves off it first.
            if (behind && !extra) PillButton(stringResource(CoreR.string.go_live), { playButton.requestFocus(); playback.skipToNewest() }, icon = null, kind = ButtonKind.SECONDARY)
        }
        Box(Modifier.padding(horizontal = 28.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
                // Catch-up: back and forward by the step from Settings.
                if (canRewind) RoundButton(Icons.Filled.Replay, "−${stepLabel(stepSec)}", { playback.skip(-stepSec * 1_000L) }, inside = stepInside(stepSec))
                if (extra) onChannels?.let { ChannelsButton(it, Modifier.focusRequester(playButton), size = 76.px) }
                else RoundButton(
                    if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    null, playback::togglePause,
                    Modifier.focusRequester(playButton), size = 76.px,
                    contentDescription = stringResource(if (paused) CoreR.string.play else CoreR.string.pause),
                )
                // At live there is nothing ahead: greyed out, once the focus has left it (it would have nowhere to be).
                var forwardFocused by remember { mutableStateOf(false) }
                if (canRewind) RoundButton(Icons.Filled.Replay, "+${stepLabel(stepSec)}", { playback.skip(stepSec * 1_000L) },
                    Modifier.onFocusChanged { forwardFocused = it.hasFocus }, enabled = behind || forwardFocused, inside = stepInside(stepSec), mirrored = true)
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px, Alignment.End)) {
            if (!extra) onChannels?.let { ChannelsButton(it) }
            // The channel being watched, in or out of the favourites.
            RoundButton(
                if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline, null, { app.toggleFavourite(channel.id) },
                contentDescription = stringResource(if (favourite) CoreR.string.fav_remove else CoreR.string.fav_add),
            )
            if (onOpenTracks != null) {
                RoundButton(Icons.Outlined.Subtitles, null, onOpenTracks, contentDescription = stringResource(CoreR.string.tracks))
            }
            val container = appContainer
            val account by container.session.account.collectAsState()
            val layouts = remember(account) { container.multiview.layouts }
            val screens by container.multiview.state.collectAsState()
            if (screens.layout == MvLayout.PIP) {
                RoundButton(Icons.Outlined.SwapHoriz, null, { container.multiview.swap(screens.screenAt(1)) }, contentDescription = stringResource(CoreR.string.mv_swap))
                RoundButton(Icons.Outlined.OpenWith, null, container.multiview::moveCorner, contentDescription = stringResource(CoreR.string.mv_move))
            }
            // With two screens either can go; in the grid the main one stays.
            if (screens.layout.screens == 2 || (extra && screens.extras.getOrNull(screens.active - 1) != null)) {
                RoundButton(Icons.Outlined.Close, null, { container.multiview.closeScreen(screens.active) }, contentDescription = stringResource(CoreR.string.mv_close_screen))
            }
            if (layouts.size > 1) LayoutButton(layouts, layout, onLayout, onMenu)
            RoundButton(Icons.Outlined.AspectRatio, null, onPictureSize, contentDescription = stringResource(CoreR.string.fit))
            }
        }
    }
}

@Composable
private fun ChannelsButton(onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 64.px) = RoundButton(
    Icons.AutoMirrored.Outlined.List, null, onClick, modifier, size = size, contentDescription = stringResource(CoreR.string.all_channels),
)

/** Picks the Multiview layout. [onMenu] hears the menu open and close (the overlay stays up). */
@Composable
private fun LayoutButton(layouts: List<MvLayout>, layout: MvLayout, onLayout: (MvLayout) -> Unit, onMenu: (Boolean) -> Unit) {
    Box {
        var menu by remember { mutableStateOf(false) }
        RoundButton(Icons.Outlined.GridView, null, { menu = true }, contentDescription = stringResource(CoreR.string.mv_title))
        LaunchedEffect(menu) { onMenu(menu) }
        if (menu) {
            ActionMenu(
                layouts.map { l ->
                    MenuAction(stringResource(l.label), if (l == layout) Icons.Filled.Check else l.icon) { onLayout(l) }
                },
                onDismiss = { menu = false },
            )
        }
    }
}

/** The rewind step from Settings as said on the buttons: "30s", "1min" (shown as −1min / +1min). */
