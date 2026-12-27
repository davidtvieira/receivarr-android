package tv.receivarr.app.core.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import java.util.concurrent.ConcurrentHashMap

/**
 * The app's mark, in one place: a dark rounded screen (soft top-to-bottom gradient and a faint
 * light edge) with an eye and a bar in a gradient of the accent colour. Everything that shows
 * the logo draws it with [drawLogo] (the sidebar's [LogoMark]), so
 * changing it here changes it everywhere. The launcher icon and TV banner are pictures made from
 * the same shapes (design/logo.svg).
 *
 * Coordinates are a 64 × 64 box; the screen fills 4…60.
 */
object Logo {
    const val BOX = 64f
    val TILE_TOP = Color(0xFF30343C)
    val TILE_BOTTOM = Color(0xFF22252B)
    /** The pupil: the screen showing through the eye. */
    val PUPIL = Color(0xFF292C33)

    val tile: Path = PathParser()
        .parsePathString("M20 4h24a16 16 0 0 1 16 16v24a16 16 0 0 1-16 16H20A16 16 0 0 1 4 44V20A16 16 0 0 1 20 4Z").toPath()
    val eye: Path = PathParser()
        .parsePathString("M32 19c-9 0-15.4 3.7-18.1 8q-.45.75 0 1.5c2.8 5.7 9.2 11.2 18.1 11.2s15.3-5.5 18.1-11.2q.45-.75 0-1.5c-2.7-4.3-9.1-8-18.1-8Z").toPath()

    val PUPIL_CENTRE = Offset(32f, 28.8f)
    const val PUPIL_R = 6f
    val GLINT = Offset(33.8f, 26.6f)
    const val GLINT_R = 2.1f
    val BAR_AT = Offset(24f, 45.75f)
    val BAR_SIZE = Size(16f, 3.5f)
}

/** The logo's shapes at one size, kept for the last sizes asked (a path drawn at its real size). */
private val scaledPaths = ConcurrentHashMap<Float, Pair<Path, Path>>()

private fun pathsAt(unit: Float): Pair<Path, Path> = scaledPaths.getOrPut(unit) {
    if (scaledPaths.size > 16) scaledPaths.clear()
    val m = Matrix().apply { scale(unit, unit) }
    Pair(
        Path().apply { addPath(Logo.tile); transform(m) },
        Path().apply { addPath(Logo.eye); transform(m) },
    )
}

/**
 * Draws the logo with 1 logo unit = [unit] px. Everything is drawn at its real size, never a
 * 64-unit logo scaled up: some TV GPUs drop gradient-filled paths drawn through a big canvas
 * scale (the logo then showed only its pupil and bar).
 */
fun DrawScope.drawLogo(accent: Color, unit: Float = 1f) {
    val (tile, eye) = pathsAt(unit)
    fun o(v: Offset) = Offset(v.x * unit, v.y * unit)
    drawPath(tile, Brush.verticalGradient(listOf(Logo.TILE_TOP, Logo.TILE_BOTTOM), startY = 4f * unit, endY = 60f * unit))
    drawPath(tile, Color(0xFFFAFAFA).copy(alpha = 0.08f), style = Stroke(width = unit))
    val ink = Brush.linearGradient(
        listOf(lerp(accent, Color(0xFFFAFAFA), 0.22f), lerp(accent, Color(0xFF0B0B0D), 0.12f)),
        start = Offset(14f * unit, 19f * unit), end = Offset(50f * unit, 50f * unit),
    )
    drawPath(eye, ink)
    drawCircle(Logo.PUPIL, Logo.PUPIL_R * unit, o(Logo.PUPIL_CENTRE))
    drawCircle(ink, Logo.GLINT_R * unit, o(Logo.GLINT))
    drawRoundRect(
        ink, o(Logo.BAR_AT), Size(Logo.BAR_SIZE.width * unit, Logo.BAR_SIZE.height * unit),
        CornerRadius(Logo.BAR_SIZE.height * unit / 2),
    )
}
