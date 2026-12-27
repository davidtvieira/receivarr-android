package tv.receivarr.app.core.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import tv.receivarr.app.core.data.Accent
import tv.receivarr.app.core.data.Look

/** The design's colour tokens: two neutral greys, one accent, never pure white or black. */
@Immutable
data class AppColors(
    val bg: Color,
    val surface: Color,
    val surfaceFocus: Color,
    val border: Color,
    val borderSoft: Color,
    val tint: Color,
    val text: Color,
    val textDim: Color,
    val muted: Color,
    val accent: Color,
    val accentPressed: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val selected: Color,
    val danger: Color = Color(0xFFE5484D),
    val warning: Color = Color(0xFFE8A33D),
    val isDark: Boolean,
    /** Focused controls: a solid fill that stands out from the page, and the content on it. */
    val focus: Color = if (isDark) Color(0xFFF4F4F5) else Color(0xFF18181B),
    val onFocus: Color = if (isDark) Color(0xFF111318) else Color(0xFFF4F4F5),
)

/** The accent [a] stands for in a dark or light theme (e.g. for a swatch). */
fun accentColor(a: Accent, dark: Boolean): Color = accentPair(a, dark).first

private fun accentPair(a: Accent, dark: Boolean): Pair<Color, Color> = when (a) {
    Accent.GREEN -> Color(0xFF3BA882) to Color(0xFF2F8C6C)
    Accent.OCEAN -> Color(0xFF3B82F6) to Color(0xFF2563EB)
    Accent.VIOLET -> Color(0xFF8B5CF6) to Color(0xFF7C3AED)
    Accent.AMBER -> Color(0xFFEA7A1F) to Color(0xFFC96410)
    // Mid grey in the dark theme, so "selected" never looks like the near-white focus.
    Accent.MONO -> if (dark) Color(0xFFA1A1AA) to Color(0xFF8A8A93) else Color(0xFF27272A) to Color(0xFF18181B)
}

/** "System" turned into the dark or light the device is in now. */
@Composable
fun Look.resolved(): Look = if (system) copy(dark = isSystemInDarkTheme()) else this

fun appColors(look: Look): AppColors {
    val dark = look.dark
    val (accent, pressed) = accentPair(look.accent, dark)
    val onAccent = if (look.accent == Accent.MONO && dark) Color(0xFF18181B) else Color(0xFFFBFBFC)
    return if (dark) AppColors(
        bg = Color(0xFF141417), surface = Color(0xFF1F1F23), surfaceFocus = Color(0xFF2F2F34),
        border = Color(0xFF3F3F46), borderSoft = Color(0xFF2E2E33), tint = Color(0x14FAFAFA),
        text = Color(0xFFFAFAFA), textDim = Color(0xFFD4D4D8), muted = Color(0xFFA1A1AA),
        accent = accent, accentPressed = pressed, accentSoft = accent.copy(alpha = 0.16f),
        onAccent = onAccent, selected = lerp(accent, Color(0xFF0B0B0D), 0.38f), isDark = true,
    ) else AppColors(
        bg = Color(0xFFF1F3F6), surface = Color(0xFFFBFBFC), surfaceFocus = Color(0xFFECEEF3),
        border = Color(0xFFD5D9E1), borderSoft = Color(0xFFE4E7ED), tint = Color(0x0F111318),
        text = Color(0xFF111318), textDim = Color(0xFF3A3F4A), muted = Color(0xFF6B7280),
        accent = accent, accentPressed = pressed, accentSoft = accent.copy(alpha = 0.10f),
        onAccent = onAccent, selected = lerp(accent, Color(0xFF0B0B0D), 0.38f), isDark = false,
    )
}

/** The colours in use: each app's theme sets them, and a TV player sets its own. */
val LocalColors = staticCompositionLocalOf { appColors(Look()) }
