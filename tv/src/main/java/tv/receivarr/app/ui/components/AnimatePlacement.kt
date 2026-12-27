package tv.receivarr.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.round
import kotlinx.coroutines.launch
import tv.receivarr.app.core.ui.motion

/**
 * Slides an item to its new place when a non-lazy layout (a Row, a FlowRow) moves it, e.g. on
 * reorder, instead of jumping, on the app's one motion (the Animations setting applies as everywhere).
 */
@Composable
fun Modifier.animatePlacement(): Modifier {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(IntOffset.Zero, IntOffset.VectorConverter) }
    val holder = remember { arrayOfNulls<IntOffset>(1) }
    return this
        .onPlaced { coords ->
            val now = coords.positionInParent().round()
            val before = holder[0]
            holder[0] = now
            if (before != null && before != now) {
                // Start from where it was drawn, ease to zero.
                val from = offset.value + (before - now)
                scope.launch {
                    offset.snapTo(from)
                    offset.animateTo(IntOffset.Zero, motion())
                }
            }
        }
        .layout { m, c ->
            val p = m.measure(c)
            layout(p.width, p.height) { p.place(offset.value) }
        }
}
