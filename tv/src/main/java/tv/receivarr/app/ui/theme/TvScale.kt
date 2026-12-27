package tv.receivarr.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/** The layout's width in dp. Below the design's 960 (1920 px at [px]'s 2:1) so everything reads from the sofa: 20% larger, all in proportion. */
private const val DESIGN_WIDTH_DP = 800f

/**
 * Makes the UI the same size on every TV: TVs report all sorts of densities for the
 * same 1080p or 4K panel, so the density is derived from the screen width instead,
 * and the system font scale is ignored (the type scale is already sized for a sofa).
 */
@Composable
fun TvScale(content: @Composable () -> Unit) {
    val width = LocalWindowInfo.current.containerSize.width
    val density = if (width > 0) Density(width / DESIGN_WIDTH_DP, 1f) else LocalDensity.current
    CompositionLocalProvider(LocalDensity provides density, content = content)
}

/** A full-screen dialog window; windows don't inherit the scale, so it is applied again inside. */
@Composable
fun TvDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        // Android's own window animation is not ours to time or turn off with the setting: none.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setWindowAnimations(0) }
        TvScale(content)
    }
}
