package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.DangerButton
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.data.Pending
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.model.SeriesRule
import tv.receivarr.app.core.player.RecordingToPlay
import tv.receivarr.app.core.ui.dayLabel
import tv.receivarr.app.core.ui.durationLabel
import tv.receivarr.app.core.ui.gbLabel
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.app.core.ui.sizeLabel
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.core.R as CoreR

/** As on the TV: recording now, scheduled, every episode, recorded, then other people's. */
@Composable
fun RecordingsScreen(container: CoreContainer, onPlay: (Channel, List<Channel>) -> Unit, onPlayRecording: (RecordingToPlay) -> Unit, onBack: () -> Unit) {
    val repo = container.recordings
    val data by repo.data.collectAsStateWithLifecycle()
    val tv by container.tv.data.collectAsStateWithLifecycle()
    val now = rememberNow()
    var pending by remember { mutableStateOf<Pending?>(null) }
    // While the page is open the list is refreshed more often.
    DisposableEffect(Unit) {
        repo.fast.value = true
        onDispose { repo.fast.value = false }
    }
    val (own, others) = data.recordings.partition { it.mine }
    val live = own.filter { it.status == RecordingStatus.RECORDING }
    val scheduled = own.filter { it.status == RecordingStatus.SCHEDULED }.sortedBy { it.start }
    val done = own.filter { it.status != RecordingStatus.RECORDING && it.status != RecordingStatus.SCHEDULED }
    val otherOrder = others.sortedWith(
        compareBy<Recording> { when (it.status) { RecordingStatus.RECORDING -> 0; RecordingStatus.SCHEDULED -> 1; else -> 2 } }.thenByDescending { it.start },
    )

    Page(stringResource(CoreR.string.nav_recordings), navigation = { BackButton(onBack) }) {
        data.storage?.let { st ->
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (st.limit > 0) {
                    LinearProgressIndicator(
                        { (st.used.toFloat() / st.limit).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(),
                        color = if (st.full) Theme.colors.danger else Theme.colors.accent,
                    )
                    Detail(stringResource(CoreR.string.rec_storage_of, gbLabel(st.used), gbLabel(st.limit)))
                } else {
                    Detail(stringResource(CoreR.string.rec_storage_used, gbLabel(st.used)))
                }
            }
        }
        if (data.recordings.isEmpty() && data.series.isEmpty()) {
            if (data.loaded) Empty(Icons.Outlined.RadioButtonChecked, stringResource(CoreR.string.rec_empty_title), stringResource(CoreR.string.rec_empty_hint))
            else Empty("…")
            return@Page
        }
        LazyColumn {
            fun section(title: Int, key: String, list: List<Recording>) {
                if (list.isEmpty()) return
                item(key = key) { SectionTitle(stringResource(title)) }
                items(list, key = { "$key${it.id}" }) { r ->
                    RecordingCard(container, r, tv.channel(r.channelId), now, onPlay = { onPlay(it, tv.channels) }, onPlayRecording) { pending = it }
                }
            }
            section(CoreR.string.rec_now, "l", live)
            section(CoreR.string.rec_scheduled, "s", scheduled)
            if (data.series.isNotEmpty()) {
                item(key = "series") { SectionTitle(stringResource(CoreR.string.rec_series)) }
                items(data.series, key = { "r${it.tvgId}${it.title}" }) { s -> SeriesCard(s, tv.channel(s.channelId), repo.canManage) { pending = Pending.StopSeries(s) } }
            }
            section(CoreR.string.rec_recorded, "d", done)
            section(CoreR.string.rec_others, "o", otherOrder)
        }
    }
    pending?.let { p ->
        Confirm(
            stringResource(p.title), "${p.name}\n\n${stringResource(p.message)}", stringResource(p.confirm),
            danger = true, onConfirm = { pending = null; p.run(repo) }, onDismiss = { pending = null },
        )
    }
}

@Composable
private fun RecordingCard(
    container: CoreContainer, r: Recording, channel: Channel?, now: Long,
    onPlay: (Channel) -> Unit, onPlayRecording: (RecordingToPlay) -> Unit, ask: (Pending) -> Unit,
) {
    val manage = container.recordings.canManage
    val locale = LocalConfiguration.current.locales[0]
    val from = r.actualFrom ?: r.start
    val to = r.actualTo ?: r.end
    val meta = when (r.status) {
        RecordingStatus.RECORDING, RecordingStatus.UNKNOWN -> ""
        RecordingStatus.SCHEDULED -> "${dayLabel(r.start, locale)} · ${timeRange(r.start, r.end)}"
        else -> listOfNotNull(dayLabel(from, locale), timeRange(from, to), durationLabel(to - from), r.bytes.takeIf { it > 0 }?.let(::sizeLabel)).joinToString(" · ")
    }
    // Someone else's: who started it, in front of the rest.
    val by = if (r.mine) null else r.startedBy?.let { stringResource(CoreR.string.rec_started_by, it) } ?: stringResource(CoreR.string.rec_started_unknown)
    val c = Theme.colors
    val (label, ground, ink) = when (r.status) {
        RecordingStatus.RECORDING -> Triple(CoreR.string.rec_status_recording, c.danger.copy(alpha = 0.18f), c.danger)
        RecordingStatus.SCHEDULED -> Triple(CoreR.string.rec_status_scheduled, c.tint, c.text)
        RecordingStatus.COMPLETED -> Triple(CoreR.string.rec_status_completed, c.tint, c.textDim)
        RecordingStatus.STOPPED -> Triple(CoreR.string.rec_status_stopped, c.tint, c.textDim)
        RecordingStatus.INTERRUPTED -> Triple(CoreR.string.rec_status_interrupted, c.warning.copy(alpha = 0.2f), c.warning)
        RecordingStatus.FAILED -> Triple(CoreR.string.rec_status_failed, c.danger.copy(alpha = 0.2f), c.danger)
        RecordingStatus.UNKNOWN -> Triple(CoreR.string.rec_status_unknown, c.tint, c.textDim)
    }
    Item(channel, r.title, listOfNotNull(by, meta.takeIf { it.isNotEmpty() }).joinToString(" · "), { Pill(stringResource(label), ground, ink) }, actions = {
        when (r.status) {
            RecordingStatus.RECORDING -> {
                if (channel != null) ActionButton(stringResource(CoreR.string.watch_live), { onPlay(channel) }, Icons.Filled.PlayArrow)
                if (manage) DangerButton(stringResource(CoreR.string.rec_stop), { ask(Pending.Stop(r)) }, Icons.Filled.Stop)
            }
            RecordingStatus.SCHEDULED ->
                if (manage) DangerButton(stringResource(CoreR.string.rec_cancel), { ask(Pending.Cancel(r)) }, Icons.Outlined.EventBusy)
            else -> {
                val url = container.recordings.fileUrl(r.id)
                // A locked channel's recording asks for the PIN first.
                if (r.hasFile && channel != null && url != null) {
                    ActionButton(
                        stringResource(CoreR.string.play),
                        { container.parental.guard(channel) { onPlayRecording(RecordingToPlay(url, r.title, channel, from, to)) } }, Icons.Filled.PlayArrow,
                    )
                }
                if (manage) DangerButton(stringResource(CoreR.string.rec_delete), { ask(Pending.Delete(r)) }, Icons.Outlined.Delete)
            }
        }
    }) {
        if (r.status == RecordingStatus.RECORDING) {
            LinearProgressIndicator({ ((now - r.start).toFloat() / (r.end - r.start)).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = c.danger)
            Detail("${hhmm(r.start)} – ${hhmm(r.end)} · " + stringResource(CoreR.string.rec_left, durationLabel(r.end - now)))
        }
    }
}

@Composable
private fun SeriesCard(s: SeriesRule, channel: Channel?, manage: Boolean, onStop: () -> Unit) =
    Item(channel, s.title, channel?.name.orEmpty(), {}, actions = {
        if (manage) DangerButton(stringResource(CoreR.string.rec_stop), onStop, Icons.Filled.Stop)
    }) {}

@Composable
private fun Item(
    channel: Channel?, title: String, meta: String, pill: @Composable () -> Unit,
    actions: @Composable () -> Unit, extra: @Composable () -> Unit,
) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(Modifier.padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (channel != null) Logo(channel, Modifier.size(64.dp, 36.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (meta.isNotEmpty()) Detail(meta)
                }
                pill()
            }
            extra()
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}
