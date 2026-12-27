package tv.receivarr.app.ui.details

import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.util.MINUTE_MS
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.RoundButton
import tv.receivarr.app.core.ui.SecondaryButton
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.dialogs.CenterModal
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * A past programme: one Watch button. Pressed, a small modal offers From the start or From a
 * time (− / + move it 5 minutes). Back closes it.
 */
@Composable
internal fun WatchChoice(p: Programme, now: Long, modifier: Modifier, onReplay: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ActionButton(stringResource(CoreR.string.watch), { open = true }, icon = Icons.Filled.PlayArrow, modifier = modifier)
    if (!open) return
    val first = rememberFocusWhenShown()
    CenterModal({ open = false }, width = 760) {
        // Quiet: the title and its time, then the two ways in, in neutral buttons.
        Column(verticalArrangement = Arrangement.spacedBy(4.px)) {
            Text(p.title, style = Theme.type.h3, color = Theme.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(timeRange(p.start, p.end), style = Theme.type.body, color = Theme.colors.muted)
        }
        val step = 5 * MINUTE_MS
        val last = (minOf(p.end, now) - p.start - MINUTE_MS).coerceAtLeast(0L)
        var offset by remember { mutableStateOf(minOf(step * 2, last)) }
        SecondaryButton(
            stringResource(CoreR.string.watch_from_start), { onReplay(0L) }, icon = Icons.Outlined.History,
            modifier = Modifier.fillMaxWidth().focusRequester(first),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
            RoundButton(Icons.Outlined.Remove, null, { offset = (offset - step).coerceAtLeast(0L) }, size = 56.px, contentDescription = "−5 min")
            SecondaryButton(
                stringResource(CoreR.string.watch_from_time, hhmm(p.start + offset)), { onReplay(offset) },
                icon = Icons.Filled.PlayArrow, modifier = Modifier.weight(1f),
            )
            RoundButton(Icons.Outlined.Add, null, { offset = (offset + step).coerceAtMost(last) }, size = 56.px, contentDescription = "+5 min")
        }
    }
}
