package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.LocalColors
import android.graphics.Color.TRANSPARENT
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.lerp
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.ui.AppColors
import tv.receivarr.app.core.ui.appColors

/** The same colour tokens as the TV app: `Theme.colors.accent`. */
object Theme {
    val colors: AppColors @Composable get() = LocalColors.current
}

/** The TV app's colours, accent and light or dark choice, as a Material 3 theme. */
@Composable
fun MobileTheme(look: Look, content: @Composable () -> Unit) {
    val c = appColors(look)
    val base = if (c.isDark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.accent, onPrimary = c.onAccent,
        secondaryContainer = lerp(c.surface, c.accent, 0.24f), onSecondaryContainer = c.text,
        background = c.bg, onBackground = c.text, surface = c.bg, onSurface = c.text, onSurfaceVariant = c.muted,
        surfaceContainerLowest = c.bg, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surfaceFocus,
        outline = c.border, outlineVariant = c.borderSoft, error = c.danger,
    )
    val dark = c.isDark
    val activity = LocalActivity.current as? ComponentActivity
    DisposableEffect(activity, dark) {
        barsOnDark = dark
        activity?.followTheme()
        onDispose {}
    }
    CompositionLocalProvider(LocalColors provides c) { MaterialTheme(colorScheme = scheme, content = content) }
}

/** The app's theme, as the system bars were last told. */
private var barsOnDark = true

/**
 * Edge to edge, with the system bars' clock and icons in the app's theme, not the phone's: white on dark. Android goes
 * back to the first style an activity was given whenever something changes (rotation, the phone's own theme), so
 * every one reads the theme there is by then, and nothing else may set a style.
 */
internal fun ComponentActivity.followTheme() = enableEdgeToEdge(
    statusBarStyle = SystemBarStyle.auto(TRANSPARENT, TRANSPARENT) { barsOnDark },
    navigationBarStyle = SystemBarStyle.auto(0xE6F1F3F6.toInt(), 0x80141417.toInt()) { barsOnDark },
)

/** Over video, whatever the theme. */
internal val Ink = Color(0xFF0B0B0D)
internal val Paper = Color(0xFFF4F4F5)
