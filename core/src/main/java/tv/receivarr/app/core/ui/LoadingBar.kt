package tv.receivarr.app.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics

/** How far loading is, under the loading animation: size it with [modifier]. */
@Composable
fun LoadingBar(progress: () -> Float, accent: Color, track: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress(), 0f..1f) }) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = round)
        drawRoundRect(accent, size = Size(size.width * progress().coerceIn(0f, 1f), size.height), cornerRadius = round)
    }
}
