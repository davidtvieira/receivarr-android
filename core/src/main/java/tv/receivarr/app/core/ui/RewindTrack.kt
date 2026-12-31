package tv.receivarr.app.core.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath

/** What was broadcast already, between the picture and live: the same colour, softer. */
private const val AIRED_ALPHA = 0.45f

/**
 * The rewind bar's track, as on the web, in shares of the width (0..1): [accent] up to the picture ([at]),
 * softer from there to live ([live]), and [track] for what is still to come.
 */
fun DrawScope.rewindTrack(at: Float, live: Float, accent: Color, track: Color, height: Float) {
    val top = (size.height - height) / 2
    val shape = Path().apply { addRoundRect(RoundRect(0f, top, size.width, top + height, CornerRadius(height / 2))) }
    clipPath(shape) {
        drawRect(track, Offset(0f, top), Size(size.width, height))
        if (live > at) drawRect(accent.copy(alpha = accent.alpha * AIRED_ALPHA), Offset(at * size.width, top), Size((live - at) * size.width, height))
        drawRect(accent, Offset(0f, top), Size(at * size.width, height))
    }
}
