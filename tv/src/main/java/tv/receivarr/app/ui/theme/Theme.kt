package tv.receivarr.app.ui.theme

import tv.receivarr.app.core.ui.LocalButtonMetrics
import tv.receivarr.app.core.ui.ButtonMetrics
import tv.receivarr.app.core.ui.LocalColors
import tv.receivarr.app.core.ui.appColors
import tv.receivarr.app.core.ui.AppColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import androidx.tv.material3.lightColorScheme
import tv.receivarr.app.core.data.Look

/** The shared buttons (core, ui/Buttons.kt) sized for the sofa and driven by the remote. */
private val TvButtons = ButtonMetrics(
    remote = true, text = AppTypography.button, badge = AppTypography.pill,
    height = 44.px, sidePadding = 22.px, topPadding = 10.px, gap = 10.px, icon = 22.px, round = 64.px,
    chipHeight = 52.px, chipPadding = 22.px, chipIcon = 24.px, dot = 22.px,
)

/** Shortcut: `Theme.colors.accent`, `Theme.type.h3`. */
object Theme {
    val colors: AppColors @Composable get() = LocalColors.current
    val type: AppType get() = AppTypography
}

object Radii {
    val control = RoundedCornerShape(10.px)
    val card = RoundedCornerShape(16.px)
    val programme = RoundedCornerShape(12.px)
    val tile = RoundedCornerShape(14.px)
    val dialog = RoundedCornerShape(24.px)
    val pill = RoundedCornerShape(percent = 50)
}

/** TV safe area: 5 % of 1920 sideways, 2.5 % of 1080 vertically (design pixels). */
object Safe {
    val horizontal = 48.px
    val vertical = 27.px
}

@Composable
fun ReceivarrTheme(look: Look, content: @Composable () -> Unit) {
    val c = appColors(look)
    val scheme = if (c.isDark) darkColorScheme(
        primary = c.accent, onPrimary = c.onAccent, background = c.bg, surface = c.surface,
        onSurface = c.text, onBackground = c.text, border = c.border, error = c.danger,
    ) else lightColorScheme(
        primary = c.accent, onPrimary = c.onAccent, background = c.bg, surface = c.surface,
        onSurface = c.text, onBackground = c.text, border = c.border, error = c.danger,
    )
    CompositionLocalProvider(LocalColors provides c, LocalButtonMetrics provides TvButtons) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/**
 * Design pixels: the design measures everything on a 1920 × 1080 screen, which
 * Android TV lays out as 960 × 540 dp. `92.px` is the design's 92 px.
 */
val Number.px: Dp get() = (toFloat() / 2f).dp
