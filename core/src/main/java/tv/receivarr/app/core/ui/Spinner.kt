package tv.receivarr.app.core.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp

/** One turn of the whole ring, and one stretch of the arc: out of step, so it never seems to repeat. */
private const val TURN_NANOS = 1_600_000_000L
private const val STRETCH_NANOS = 1_300_000_000L
private val Stretch = CubicBezierEasing(.45f, 0f, .3f, 1f)

/**
 * The apps' one loading animation, in the theme's [color]: an arc that shoots forward, stretches and
 * catches up with itself over a faint ring. Same timing as the web app's (ui.css, .spinner).
 */
@Composable
fun Spinner(color: Color, size: Dp, modifier: Modifier = Modifier) {
    // Driven by the frame clock itself, not an animation spec: it keeps moving when the
    // Animations setting is off (a still one would look stuck). Nothing else does.
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { now -> time = now - start }
    }
    Canvas(modifier.size(size)) {
        val turn = time % TURN_NANOS / TURN_NANOS.toFloat()
        val step = time % STRETCH_NANOS / STRETCH_NANOS.toFloat() * 2f
        // In parts of the ring: grows from 4% to 70% while its tail creeps, then the tail catches up.
        val f = Stretch.transform(step % 1f)
        val length = if (step < 1f) lerp(.04f, .70f, f) else lerp(.70f, .04f, f)
        val tail = if (step < 1f) lerp(0f, .15f, f) else lerp(.15f, 1f, f)
        val width = this.size.minDimension / 8f
        val at = Offset(width / 2, width / 2)
        val ring = Size(this.size.width - width, this.size.height - width)
        drawArc(color.copy(alpha = .18f), 0f, 360f, useCenter = false, topLeft = at, size = ring, style = Stroke(width))
        drawArc(color, (turn + tail) * 360f - 90f, length * 360f, useCenter = false, topLeft = at, size = ring, style = Stroke(width, cap = StrokeCap.Round))
    }
}
