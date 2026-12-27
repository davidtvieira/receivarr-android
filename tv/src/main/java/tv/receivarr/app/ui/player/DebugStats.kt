package tv.receivarr.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.tv.material3.Text
import java.util.Locale
import kotlinx.coroutines.delay
import tv.receivarr.app.core.player.PlaybackManager
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * Debug builds only: one line over the player saying whether auto frame rate is on, what it
 * reads from the stream and asks for, and what the TV is really showing.
 */
@Composable
fun DebugStats(playback: PlaybackManager, autoFps: Boolean, fps: Double, modifier: Modifier = Modifier) {
    val activity = LocalContext.current.findActivity() ?: return
    // The display and the video size change without telling Compose: looked at every second.
    val line by produceState("", autoFps, fps) {
        while (true) {
            val display = activity.currentDisplay()
            val screen = display.mode
            val asked = display.supportedModes.firstOrNull { it.modeId == activity.window.attributes.preferredDisplayModeId }
            val video = playback.player.videoSize
            value = debugLine(
                autoFps, fps, video.width, video.height,
                screen.physicalWidth, screen.physicalHeight, screen.refreshRate, asked?.refreshRate,
            )
            delay(1_000)
        }
    }
    Text(
        line,
        modifier = modifier
            .background(Theme.colors.bg.copy(alpha = 0.8f), RoundedCornerShape(8.px))
            .padding(horizontal = 16.px, vertical = 8.px),
        style = Theme.type.label,
        color = Theme.colors.text,
    )
}

/** [asked]: the refresh rate auto frame rate asked the TV for; null when it asked for none. */
internal fun debugLine(
    autoFps: Boolean, fps: Double, videoWidth: Int, videoHeight: Int,
    screenWidth: Int, screenHeight: Int, hz: Float, asked: Float?,
): String {
    fun n(v: Number) = String.format(Locale.US, "%.2f", v.toDouble()).removeSuffix("0").removeSuffix("0").removeSuffix(".")
    val afr = when {
        !autoFps -> "AFR off"
        asked != null -> "AFR asked ${n(asked)} Hz"
        fps <= 0 -> "AFR on, reading"
        else -> "AFR on, no matching mode"
    }
    val stream = if (fps > 0) "${n(fps)} fps" else "? fps"
    val video = if (videoWidth > 0) "${videoWidth}x$videoHeight" else "?"
    return "$afr  ·  stream $stream  ·  video $video  ·  screen ${screenWidth}x$screenHeight @ ${n(hz)} Hz"
}
