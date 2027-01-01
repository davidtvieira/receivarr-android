package tv.receivarr.mobile.ui

import android.app.Activity
import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import tv.receivarr.core.R as CoreR

/** What holding and dragging changes, by where the finger is: brightness left, volume right, nothing between. */
internal enum class Swipe { BRIGHTNESS, NONE, VOLUME }

internal fun swipeAt(x: Float, width: Int): Swipe = when {
    x < width / 3f -> Swipe.BRIGHTNESS
    x > width * 2 / 3f -> Swipe.VOLUME
    else -> Swipe.NONE
}

/**
 * A tap, and a double tap on a side: rewind on the left, forward on the right. Between them a double
 * tap is just a tap.
 */
internal fun Modifier.playerTaps(onTap: () -> Unit, onSkip: (forward: Boolean) -> Unit): Modifier = pointerInput(Unit) {
    detectTapGestures(
        onDoubleTap = { at ->
            val side = swipeAt(at.x, size.width)
            if (side == Swipe.NONE) onTap() else onSkip(side == Swipe.VOLUME)
        },
        onTap = { onTap() },
    )
}

/** No brightness of the window's own: Android's applies, automatic if it is set to that. */
private const val AUTO = -1f

/** This player's own screen brightness (put back on leaving) and the media volume, both 0 to 1. */
internal class Levels(private val activity: Activity?) {
    private val audio = activity?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val before = activity?.window?.attributes?.screenBrightness ?: -1f

    /**
     * Android's own slider was moved (in the shade, which takes the window's focus): let go of
     * this player's brightness so Android's counts, until the next swipe here. Automatic
     * brightness also writes the setting, but with the player in focus, and is left alone.
     */
    fun systemBrightnessChanged() {
        if (activity?.hasWindowFocus() == false) brightness(AUTO)
    }

    /** What is being changed and its level, shown for a moment. */
    var shown by mutableStateOf<Pair<Swipe, Float>?>(null)
    private var level = 0f

    fun start(what: Swipe) {
        level = if (what == Swipe.VOLUME) {
            audio?.let { it.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / it.getStreamMaxVolume(AudioManager.STREAM_MUSIC) } ?: 0f
        } else {
            val own = activity?.window?.attributes?.screenBrightness ?: -1f
            if (own >= 0) own
            else activity?.let { Settings.System.getInt(it.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f }?.coerceIn(0f, 1f) ?: 0.5f
        }
        shown = what to level
    }

    fun change(what: Swipe, by: Float) {
        level = (level + by).coerceIn(0f, 1f)
        if (what == Swipe.VOLUME) {
            audio?.let { it.setStreamVolume(AudioManager.STREAM_MUSIC, (level * it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0) }
        } else brightness(if (level > 0f) level else AUTO) // all the way down: Android decides again
        shown = what to level
    }

    fun restore() = brightness(before)

    private fun brightness(value: Float) {
        val window = activity?.window ?: return
        window.attributes = window.attributes.apply { screenBrightness = value }
    }
}

@Composable
internal fun rememberLevels(): Levels {
    val activity = LocalActivity.current
    val levels = remember(activity) { Levels(activity) }
    DisposableEffect(levels) {
        val resolver = activity?.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = levels.systemBrightnessChanged()
        }
        resolver?.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, observer)
        onDispose {
            resolver?.unregisterContentObserver(observer)
            levels.restore()
        }
    }
    return levels
}

/**
 * The player's finger gestures: pinch out to fill the screen and in to fit ([onPinch] with every move,
 * [onPinched] when the fingers lift, both with how far they spread since the start); hold a side for a
 * moment, then drag, for brightness (left) or volume (right). A plain swipe does nothing.
 */
internal fun Modifier.playerGestures(
    levels: Levels, onHold: () -> Unit, onPinch: (zoom: Float) -> Unit, onPinched: (zoom: Float) -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val what = swipeAt(down.position.x, size.width)
        var zoom = 1f
        var pinching = false
        var mayHold = what != Swipe.NONE
        var held = false
        var at = down.uptimeMillis
        while (true) {
            val event = if (mayHold && !held) {
                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis - (at - down.uptimeMillis)) { awaitPointerEvent() }
            } else awaitPointerEvent()
            if (event == null) {
                held = true
                levels.start(what)
                onHold()
                continue
            }
            at = event.changes.first().uptimeMillis
            // Something on top (a list, a button) took the finger.
            if (event.changes.any { it.isConsumed }) {
                if (pinching) onPinched(1f)
                return@awaitEachGesture
            }
            if (event.changes.count { it.pressed } > 1) {
                pinching = true
                mayHold = false
                zoom *= event.calculateZoom()
                event.changes.forEach { it.consume() }
                onPinch(zoom)
            } else if (!pinching) {
                val change = event.changes.first()
                val moved = (change.position - down.position).getDistance()
                if (held) {
                    // Most of the screen's height goes from nothing to full.
                    levels.change(what, -change.positionChange().y / (size.height * 0.8f))
                    // Also the lifting of the finger, so that holding isn't taken for a tap.
                    change.consume()
                } else {
                    if (moved > viewConfiguration.touchSlop) {
                        mayHold = false
                        change.consume() // a swipe isn't a tap
                    }
                }
            }
            if (event.changes.none { it.pressed }) break
        }
        if (pinching) onPinched(zoom)
    }
}

/** The level being changed, at the top of the picture. */
@Composable
internal fun LevelBadge(levels: Levels, modifier: Modifier = Modifier) {
    val (what, level) = levels.shown ?: return
    LaunchedEffect(what, level) {
        delay(900)
        levels.shown = null
    }
    Row(
        modifier.background(Ink.copy(alpha = 0.75f), MaterialTheme.shapes.large).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(if (what == Swipe.VOLUME) Icons.AutoMirrored.Outlined.VolumeUp else Icons.Outlined.BrightnessMedium, null, tint = Paper)
        val auto = what == Swipe.BRIGHTNESS && level <= 0f
        Text(if (auto) stringResource(CoreR.string.brightness_auto) else "${(level * 100).roundToInt()}%", color = Paper, style = MaterialTheme.typography.titleMedium)
    }
}
