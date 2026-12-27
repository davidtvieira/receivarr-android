package tv.receivarr.app.ui.player

import android.util.Log
import tv.receivarr.app.BuildConfig
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.Display
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Auto frame rate, as TiviMate and Kodi do it: while [fps] is known, asks the TV for the display
 * mode at the same resolution whose refresh rate is a whole multiple of it (25 fps → 50 Hz, 24 →
 * 24 Hz, 30 → 60 Hz); back to the TV's own choice when the player closes.
 */
@Composable
fun AutoFrameRate(enabled: Boolean, fps: Double) {
    val activity = LocalContext.current.findActivity() ?: return
    LaunchedEffect(enabled, (fps * 100).roundToInt()) {
        // Not known yet (a channel just changed): the mode stays, so the screen doesn't switch twice.
        if (enabled && fps <= 0) return@LaunchedEffect
        val mode = if (enabled) matchingMode(activity.currentDisplay(), fps) else null
        if (BuildConfig.DEBUG) Log.i("FrameRate", "source $fps fps -> display mode ${mode?.modeId ?: 0} (${mode?.refreshRate ?: 0} Hz)")
        activity.preferMode(mode?.modeId ?: 0)
    }
    DisposableEffect(Unit) { onDispose { activity.preferMode(0) } }
}

@Suppress("DEPRECATION")
internal fun Activity.currentDisplay(): Display =
    (if (Build.VERSION.SDK_INT >= 30) runCatching { display }.getOrNull() else null) ?: windowManager.defaultDisplay

private fun Activity.preferMode(id: Int) {
    val attrs = window.attributes
    if (attrs.preferredDisplayModeId == id) return
    window.attributes = attrs.apply { preferredDisplayModeId = id }
}

private fun matchingMode(display: Display, fps: Double): Display.Mode? {
    val now = display.mode
    // Films (23.976/24) can run at 24 Hz itself; everything else at 48 Hz or more.
    val minRate = if (fps in 23.0..24.5) 23.0 else 47.0
    return display.supportedModes
        .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
        .filter { m ->
            val k = m.refreshRate / fps
            k >= 0.99 && abs(k - k.roundToInt()) < 0.01 && m.refreshRate >= minRate
        }
        .minByOrNull { it.refreshRate }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
