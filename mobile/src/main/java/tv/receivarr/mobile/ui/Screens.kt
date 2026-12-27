package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.core.ui.RoundButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedCard
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.style.TextOverflow
import tv.receivarr.app.core.model.Channel
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.animation.core.animateDpAsState
import tv.receivarr.app.core.ui.motion
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.BiasAlignment
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import android.view.SurfaceView
import android.view.View
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.data.PictureSize
import tv.receivarr.app.core.player.MultiviewState
import tv.receivarr.app.core.player.MvLayout
import tv.receivarr.app.core.player.PlaybackState
import tv.receivarr.app.core.player.resizeMode
import tv.receivarr.core.R as CoreR

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun Video(player: Player?, size: PictureSize, onTop: Boolean = false, modifier: Modifier = Modifier.fillMaxSize()) =
    AndroidView(
        factory = {
            PlayerView(it).apply {
                useController = false
                keepScreenOn = true
                // A small screen drawn over a full one (Multiview's picture-in-picture).
                if (onTop) (videoSurfaceView as? SurfaceView)?.setZOrderMediaOverlay(true)
            }
        },
        update = { it.show(player); it.resize(size.resizeMode) },
        onRelease = { it.player = null },
        modifier = modifier,
    )

/** Handed another stream (a swap), the last picture stays until the new one draws, not black. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun PlayerView.show(next: Player?) {
    if (player === next) return
    setKeepContentOnPlayerReset(player != null && next != null)
    player = next
    setKeepContentOnPlayerReset(false)
}

private const val RESIZE_MS = 250L

/**
 * A new picture size (a pinch, or the button), growing or shrinking into place: the surface is laid
 * out at its new size at once, drawn at the old one and eased from there.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun PlayerView.resize(mode: Int) {
    if (resizeMode == mode) return
    val surface = videoSurfaceView
    val width = surface?.width ?: 0
    val height = surface?.height ?: 0
    resizeMode = mode
    if (surface == null || width == 0 || height == 0) return
    surface.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
        override fun onLayoutChange(v: View, left: Int, top: Int, right: Int, bottom: Int, oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
            v.removeOnLayoutChangeListener(this)
            if (right - left == 0 || bottom - top == 0) return
            v.scaleX = width.toFloat() / (right - left)
            v.scaleY = height.toFloat() / (bottom - top)
            v.animate().scaleX(1f).scaleY(1f).setDuration(RESIZE_MS).start()
        }
    })
}

/** The video, or Multiview's screens: each has its own sound button, as on the web. */

@Composable
internal fun Screens(
    container: CoreContainer, mv: MultiviewState, state: PlaybackState, size: PictureSize, controls: Boolean,
    onTap: () -> Unit, onChange: (Int) -> Unit,
) {
    val multiview = container.multiview
    // Alone or behind the small window, the full-screen picture is this one view, so closing it is seamless.
    if (mv.layout == MvLayout.SINGLE || mv.layout == MvLayout.PIP) {
        val i = if (mv.layout == MvLayout.PIP) mv.screenAt(0) else 0
        Video(if (i > 0 || state.channel != null) multiview.player(i) else null, size)
        if (mv.layout == MvLayout.SINGLE) return
    }
    val channels = listOf(state.channel) + mv.extras
    val muted by container.playback.muted.collectAsStateWithLifecycle()
    val pip = mv.layout == MvLayout.PIP

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    fun Screen(place: Int, modifier: Modifier, small: Boolean = false, closable: Boolean = false, main: Boolean = false) {
        val i = mv.screenAt(place)
        // Fewer streams than the layout has places: the rest stay blank.
        if (i >= channels.size) return Box(modifier)
        val ch = channels.getOrNull(i)
        // An empty screen is solid: nothing behind it shows through. Dark in either theme, as the pictures beside it.
        val ground = if (ch == null) Modifier.background(Color(0xFF1F1F23)) else Modifier
        Box(modifier.clip(MaterialTheme.shapes.small).then(ground).border(1.dp, Paper.copy(alpha = 0.2f), MaterialTheme.shapes.small)) {
            if (ch == null) Text(stringResource(CoreR.string.mv_empty), Modifier.align(Alignment.Center), color = Paper.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            // The view belongs to the place, not the stream: a swap only hands it the other one.
            else if (!main) Video(multiview.player(i), size, small)
            // Over the video, which would otherwise keep the taps to itself.
            Box(
                Modifier.matchParentSize().combinedClickable(
                    interactionSource = null, indication = null,
                    onClick = { if (ch == null) onChange(i) else onTap() },
                    onDoubleClick = if (small && ch != null) ({ multiview.swap(i) }) else null,
                ),
            )
            if (ch != null) {
                // Behind picture-in-picture the top line is the back button's: the logo beside it, the sound button across.
                Logo(
                    ch,
                    Modifier.align(Alignment.TopStart)
                        .then(if (main) Modifier.safeDrawingPadding().padding(start = if (controls) 64.dp else 14.dp, top = 18.dp) else Modifier.padding(8.dp))
                        .size(48.dp, 28.dp),
                    overVideo = true,
                )
                // Picks the screen to hear; on the one already heard, silences everything. It stays on that one.
                val heard = mv.active == i && !muted
                // Smaller in the small window.
                val button = if (small) 30.dp else 36.dp
                val icon = if (small) 17.dp else 20.dp
                if (controls) RoundButton(
                    if (heard) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    stringResource(if (heard) CoreR.string.player_mute else CoreR.string.player_unmute),
                    { multiview.setMuted(heard); multiview.setActive(i) },
                    Modifier.align(Alignment.TopEnd)
                        .then(if (main) Modifier.safeDrawingPadding().padding(top = 14.dp, end = 24.dp) else Modifier.padding(4.dp)),
                    size = button, iconSize = icon,
                    background = if (heard) Theme.colors.accent else Ink.copy(alpha = 0.7f),
                    tint = if (heard) Theme.colors.onAccent else Paper,
                )
                // Swapping is a double tap, changing channel is the list: only closing needs a button.
                if (controls && closable && (i > 0 || small)) RoundButton(
                    Icons.Outlined.Close, stringResource(CoreR.string.mv_close_screen), { multiview.closeScreen(i) }, Modifier.align(Alignment.BottomCenter).padding(6.dp),
                    size = button, iconSize = icon, background = Ink.copy(alpha = 0.7f), tint = Paper,
                )
            }
        }
    }

    @Composable
    fun RowScope.Half(place: Int) = Screen(place, Modifier.weight(1f).aspectRatio(16 / 9f), closable = true)

    val gap = Arrangement.spacedBy(8.dp)
    when (mv.layout) {
        MvLayout.SINGLE -> {}
        MvLayout.PIP -> BoxWithConstraints(Modifier.fillMaxSize()) {
            Screen(0, Modifier.fillMaxSize(), main = true)
            // Tight in its corner, moving clear of the buttons only while they show; dragged, it settles in the nearest one.
            var drag by remember { mutableStateOf(Offset.Zero) }
            val left = mv.corner % 2 == 0
            val top = mv.corner < 2
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val clear by animateDpAsState(if (controls) 72.dp else 12.dp, motion(), label = "pip")
            Screen(
                1,
                Modifier.align(BiasAlignment(if (left) -1f else 1f, if (top) -1f else 1f))
                    .padding(start = 24.dp, end = 24.dp, top = clear, bottom = clear)
                    .offset { IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) }
                    .pointerInput(mv.corner) {
                        detectDragGestures(
                            onDragEnd = {
                                val x = (if (left) 0f else width.toFloat()) + drag.x
                                val y = (if (top) 0f else height.toFloat()) + drag.y
                                drag = Offset.Zero
                                multiview.setCorner((if (y < height / 2) 0 else 2) + (if (x < width / 2) 0 else 1))
                            },
                            onDragCancel = { drag = Offset.Zero },
                        ) { change, amount -> change.consume(); drag += amount }
                    }
                    .size(200.dp, 112.dp),
                small = true, closable = true,
            )
        }
        MvLayout.ROW -> Row(Modifier.fillMaxSize().padding(8.dp), gap, Alignment.CenterVertically) { Half(0); Half(1) }
        MvLayout.COLUMN -> Column(Modifier.fillMaxSize().padding(8.dp), gap, Alignment.CenterHorizontally) {
            Screen(0, Modifier.weight(1f).aspectRatio(16 / 9f), closable = true)
            Screen(1, Modifier.weight(1f).aspectRatio(16 / 9f), closable = true)
        }
        MvLayout.GRID -> Column(Modifier.fillMaxSize().padding(8.dp), gap, Alignment.CenterHorizontally) {
            for (r in 0..1) Row(Modifier.weight(1f).aspectRatio(32 / 9f), gap) {
                Screen(r * 2, Modifier.weight(1f).fillMaxHeight(), closable = true)
                Screen(r * 2 + 1, Modifier.weight(1f).fillMaxHeight(), closable = true)
            }
        }
    }
}

/** A channel picked in Multiview: which screen does it go to? As on the web. */
@Composable
internal fun PlaceDialog(container: CoreContainer, channel: Channel, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val mv by container.multiview.state.collectAsStateWithLifecycle()
    val state by container.playback.state.collectAsStateWithLifecycle()
    val screens = listOf(state.channel) + mv.extras
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { CancelButton(stringResource(CoreR.string.cancel), onDismiss, Icons.Filled.Close) },
        title = { WindowBars(); Text(stringResource(CoreR.string.mv_where)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(channel.name, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    screens.forEachIndexed { i, ch ->
                        OutlinedCard({ onPick(i) }, Modifier.weight(1f)) {
                            Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (ch != null) Logo(ch, Modifier.size(56.dp, 32.dp)) else Icon(Icons.Outlined.Add, null, Modifier.size(32.dp))
                                Text(ch?.name ?: stringResource(CoreR.string.mv_empty), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
    )
}
