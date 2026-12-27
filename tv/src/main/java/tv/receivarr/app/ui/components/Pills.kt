package tv.receivarr.app.ui.components

import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.tv.material3.Text
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** Small upper-case pill: DIRETO / LIVE, REPLAY, status labels. */
@Composable
fun Pill(
    text: String,
    background: Color,
    color: Color,
    modifier: Modifier = Modifier,
    dot: Color? = null,
    style: TextStyle = Theme.type.pill,
    padH: Int = 14,
    padV: Int = 6,
) {
    Row(
        modifier
            .clip(Radii.pill)
            .background(background)
            .padding(horizontal = padH.px, vertical = padV.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.px),
    ) {
        if (dot != null) Box(Modifier.size(10.px).clip(CircleShape).background(dot))
        Text(text, style = style, color = color)
    }
}

/** The red-dot live pill shown on cards of programmes on now. */
@Composable
fun LivePill(modifier: Modifier = Modifier) =
    Pill(stringResource(CoreR.string.pill_live), Color(0xE6141417), Color(0xFFFAFAFA), modifier, dot = Theme.colors.danger)

/** Thin accent progress bar (programme progress, seek position). */
@Composable
fun ProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Int = 4,
    track: Color = Theme.colors.tint,
    fill: Color = Theme.colors.accent,
) {
    Box(modifier.height(height.px).clip(Radii.pill).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(Radii.pill).background(fill))
    }
}
