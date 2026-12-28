package tv.receivarr.app.ui.recordings

import tv.receivarr.app.core.ui.gbLabel
import tv.receivarr.app.core.ui.sizeLabel
import tv.receivarr.app.core.ui.durationLabel
import tv.receivarr.app.core.ui.dayLabel
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.model.RecordingStorage
import tv.receivarr.app.core.model.SeriesRule
import tv.receivarr.app.ui.components.ChannelLogo
import tv.receivarr.app.ui.components.Pill
import tv.receivarr.app.ui.components.ProgressBar
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** A recording: logo, title, when (what was really recorded, once done), status, then its actions. */
@Composable
internal fun RecordingRow(r: Recording, channel: Channel?, now: Long, actions: @Composable () -> Unit) {
    val c = Theme.colors
    val locale = LocalConfiguration.current.locales[0]
    val from = r.actualFrom ?: r.start
    val to = r.actualTo ?: r.end
    // Under the title: when (the live one shows it on its progress line instead).
    val meta = when (r.status) {
        RecordingStatus.RECORDING, RecordingStatus.UNKNOWN -> ""
        RecordingStatus.SCHEDULED -> "${dayLabel(r.start, locale)} · ${timeRange(r.start, r.end)}"
        else -> listOfNotNull(
            dayLabel(from, locale), timeRange(from, to), durationLabel(to - from), r.bytes.takeIf { it > 0 }?.let(::sizeLabel),
        ).joinToString(" · ")
    }
    // Someone else's: who started it, in front of the rest.
    val by = if (r.mine) null else r.startedBy?.let { stringResource(CoreR.string.rec_started_by, it) } ?: stringResource(CoreR.string.rec_started_unknown)
    val line = listOfNotNull(by, meta.takeIf { it.isNotEmpty() }).joinToString(" · ")
    val (pill, pillBg, pillInk) = when (r.status) {
        RecordingStatus.RECORDING -> Triple(CoreR.string.rec_status_recording, c.danger, Color(0xFFFBFBFC))
        RecordingStatus.SCHEDULED -> Triple(CoreR.string.rec_status_scheduled, c.tint, c.text)
        RecordingStatus.COMPLETED -> Triple(CoreR.string.rec_status_completed, c.tint, c.textDim)
        RecordingStatus.STOPPED -> Triple(CoreR.string.rec_status_stopped, c.tint, c.textDim)
        RecordingStatus.INTERRUPTED -> Triple(CoreR.string.rec_status_interrupted, c.warning.copy(alpha = 0.2f), c.warning)
        RecordingStatus.FAILED -> Triple(CoreR.string.rec_status_failed, c.danger.copy(alpha = 0.2f), c.danger)
        RecordingStatus.UNKNOWN -> Triple(CoreR.string.rec_status_unknown, c.tint, c.textDim)
    }
    val live = r.status == RecordingStatus.RECORDING
    Item(
        channel, r.title, line,
        pill = { Pill(stringResource(pill), pillBg, pillInk, dot = if (live) Color(0xFFFBFBFC) else null) },
        actions = actions,
    ) {
        if (live) {
            // Start · progress · end, then the time left.
            val f = ((now - r.start).toFloat() / (r.end - r.start)).coerceIn(0f, 1f)
            Row(Modifier.padding(top = 6.px), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
                Text(hhmm(r.start), style = Theme.type.body, color = c.textDim)
                ProgressBar(f, Modifier.weight(1f), height = 5, fill = c.danger)
                Text(hhmm(r.end), style = Theme.type.body, color = c.textDim)
                Text(stringResource(CoreR.string.rec_left, durationLabel(r.end - now)), style = Theme.type.body, color = c.muted)
            }
        }
    }
}

@Composable
internal fun SeriesRow(s: SeriesRule, channel: Channel?, actions: @Composable () -> Unit) =
    Item(channel, s.title, "", pill = {}, actions = actions) {}

/**
 * One row: the channel's logo on a tile, then status and channel on a small line, the title
 * bold under it, and details (when, or the live progress); the buttons at the right.
 */
@Composable
private fun Item(
    channel: Channel?,
    title: String,
    meta: String,
    pill: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    extra: @Composable () -> Unit,
) {
    val c = Theme.colors
    Row(
        Modifier.fillMaxWidth().clip(Radii.card).background(c.surface).border(1.px, c.border, Radii.card).padding(18.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.px),
    ) {
        Box(Modifier.size(width = 150.px, height = 92.px).clip(Radii.control).background(c.tint), contentAlignment = Alignment.Center) {
            if (channel != null) ChannelLogo(channel, Modifier.fillMaxSize(0.7f), initialsStyle = Theme.type.body, nameFallback = true)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
                pill()
            }
            Text(title, style = Theme.type.body.copy(fontWeight = FontWeight.Bold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Text(meta, style = Theme.type.body, color = c.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            extra()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.px)) { actions() }
    }
}

/** Shared storage: "12.4 GB of 100 GB" with a small bar, or just the size used with no limit. */
@Composable
internal fun StorageMeter(st: RecordingStorage) {
    val c = Theme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
        Icon(Icons.Outlined.Storage, null, tint = if (st.full) c.danger else c.textDim, modifier = Modifier.size(32.px))
        if (st.limit > 0) {
            val frac = (st.used.toFloat() / st.limit).coerceIn(0f, 1f)
            ProgressBar(frac, Modifier.width(320.px), height = 10, track = c.text.copy(alpha = 0.12f), fill = if (st.full) c.danger else c.accent)
            Text(stringResource(CoreR.string.rec_storage_of, gbLabel(st.used), gbLabel(st.limit)), style = Theme.type.body, color = if (st.full) c.danger else c.textDim)
        } else {
            Text(stringResource(CoreR.string.rec_storage_used, gbLabel(st.used)), style = Theme.type.body, color = c.textDim)
        }
    }
}
