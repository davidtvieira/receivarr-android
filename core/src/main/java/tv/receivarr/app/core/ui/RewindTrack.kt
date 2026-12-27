package tv.receivarr.app.core.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath

/** The rewind bar's track, as on the web: the accent up to [at] (a share of the width, 0..1). */
fun DrawScope.rewindTrack(at: Float, accent: Color, track: Color, height: Float) {
    val top = (size.height - height) / 2
    val shape = Path().apply { addRoundRect(RoundRect(0f, top, size.width, top + height, CornerRadius(height / 2))) }
    clipPath(shape) {
        drawRect(track, Offset(0f, top), Size(size.width, height))
        drawRect(accent, Offset(0f, top), Size(at * size.width, height))
    }
}
