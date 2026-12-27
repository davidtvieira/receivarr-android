package tv.receivarr.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import tv.receivarr.app.ui.theme.Theme

/**
 * The app's ground: the theme's background, a soft glow of the accent from the top right and
 * a very faint honeycomb of hexagon outlines, so large empty areas aren't flat. Kept quiet on purpose: posters and
 * text sit on it.
 */
@Composable
fun Modifier.appBackground(): Modifier {
    val c = Theme.colors
    val dot = c.text.copy(alpha = 0.04f)
    return drawBehind {
        drawRect(c.bg)
        // Honeycomb: one tile (56 × 100 units) holds a hexagon and the stem to the next row;
        // tiled, it draws the whole comb. Scaled so a cell is about 112 px wide at 1080p.
        val u = size.width / 1920f * 2f
        val tw = 56f * u
        val th = 100f * u
        val cell = Path().apply {
            moveTo(28f * u, 66f * u); lineTo(0f, 50f * u); lineTo(0f, 16f * u); lineTo(28f * u, 0f)
            lineTo(56f * u, 16f * u); lineTo(56f * u, 50f * u); lineTo(28f * u, 66f * u); lineTo(28f * u, 100f * u)
        }
        val stroke = Stroke(width = 1.5f * size.width / 1920f)
        var y = 0f
        while (y < size.height) {
            var x = 0f
            while (x < size.width) {
                translate(x, y) { drawPath(cell, dot, style = stroke) }
                x += tw
            }
            y += th
        }
    }
}
