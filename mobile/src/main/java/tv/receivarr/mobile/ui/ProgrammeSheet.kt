package tv.receivarr.mobile.ui

import tv.receivarr.app.core.thumbnail.picture
import androidx.compose.foundation.layout.width
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.SecondaryButton
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.core.ui.RoundButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import tv.receivarr.app.core.player.isOnLive
import tv.receivarr.app.core.player.isOnScreen
import androidx.compose.foundation.clickable
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.AiringState
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.model.state
import tv.receivarr.app.core.ui.cleanDescription
import tv.receivarr.app.core.ui.dayLabel
import tv.receivarr.app.core.ui.durationLabel
import tv.receivarr.app.core.ui.episodeParts
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.app.core.ui.minutesLabel
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.core.R as CoreR

private const val MINUTE = 60_000L
private const val STEP = 5 * MINUTE

/** A sheet from the bottom with a title, a line under it and a column of actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(title: String, detail: String, onDismiss: () -> Unit, text: String = "", actions: @Composable () -> Unit) {
    ModalBottomSheet(onDismiss) {
        WindowBars()
        SheetColumn {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Detail(detail)
            if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyMedium)
            actions()
        }
    }
}

@Composable
private fun SheetColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Column(
    modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) { content() }

/**
 * A programme's details, as the TV's panel: picture, channel, state and times, tags, the summary,
 * then watching (live, or from the start or a chosen time) and recording. It fits the screen with the
 * buttons always in sight: only the summary gives way, and opens whole in a window of its own. The
 * same panel over the player: with no height for a wide picture, it is a small one beside the title.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProgrammeSheet(container: CoreContainer, airing: Airing, onPlay: (Channel, List<Channel>) -> Unit, onDismiss: () -> Unit) {
    val config by container.session.config.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val (channel, p) = airing
    val now = rememberNow()
    val state = airing.state(now, config.catchup)
    var whole by remember { mutableStateOf(false) }
    val playing by container.playback.state.collectAsStateWithLifecycle()
    val screens by container.multiview.state.collectAsStateWithLifecycle()
    val watching = isOnScreen(airing, playing, screens, now)
    val onLive = isOnLive(channel, playing, screens)
    // The window's own shape, which follows the player turning the phone sideways.
    val window = LocalWindowInfo.current.containerSize
    val wide = window.width > window.height
    // Up to nearly the whole screen: the strip left above is for dragging it away.
    val tallest = with(LocalDensity.current) { (window.height * if (wide) 0.94f else 0.9f).toDp() }
    ModalBottomSheet(
        onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = if (wide) null else ({ BottomSheetDefaults.DragHandle() }),
    ) {
        WindowBars()
        Column(
            Modifier.fillMaxWidth().heightIn(max = tallest).navigationBarsPadding().padding(horizontal = 24.dp, vertical = if (wide) 12.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 12.dp),
        ) {
            val image = p.picture
            if (image != null && !wide) ProgrammeStill(image, Modifier.fillMaxWidth().aspectRatio(2.2f))
            if (image != null && wide) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                ProgrammeStill(image, Modifier.width(224.dp).aspectRatio(16f / 9f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { Heading(airing, state, now, wide) }
            } else Heading(airing, state, now, wide)
            val episode = episodeParts(p.episode)
            val genres = p.categories.distinctBy { it.trim().lowercase() }
            if (episode.isNotEmpty() || genres.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxLines = if (wide) 1 else 2) {
                    episode.forEach { Pill(it, Theme.colors.accentSoft, Theme.colors.accent) }
                    genres.forEach { Pill(it) }
                }
            }
            val description = cleanDescription(p)
            if (description.isNotBlank()) {
                var overflows by remember { mutableStateOf(false) }
                // Takes what height the rest leaves, ending in "…" where it is cut.
                Text(
                    description, Modifier.weight(1f, fill = false).clickable(enabled = overflows) { whole = true },
                    style = MaterialTheme.typography.bodyMedium, color = Theme.colors.textDim,
                    overflow = TextOverflow.Ellipsis, onTextLayout = { overflows = it.hasVisualOverflow },
                )
                if (overflows) Text(
                    stringResource(CoreR.string.show_more), Modifier.clickable { whole = true }.padding(vertical = 2.dp),
                    color = Theme.colors.accent, style = MaterialTheme.typography.labelLarge,
                )
                if (whole) AlertDialog(
                    onDismissRequest = { whole = false },
                    title = { WindowBars(); Text(p.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    text = { Text(description, Modifier.verticalScroll(rememberScrollState())) },
                    confirmButton = { CancelButton(stringResource(CoreR.string.close), { whole = false }, Icons.Filled.Close) },
                )
            }
            val open = { onDismiss(); onPlay(channel, container.tv.data.value.channels) }
            val watch: @Composable (Modifier) -> Unit = { ActionButton(stringResource(CoreR.string.watch), open, Icons.Filled.PlayArrow, it) }
            // Not on now: its channel can still be opened, live.
            val watchChannel: @Composable (Modifier) -> Unit = { SecondaryButton(stringResource(CoreR.string.watch_channel), open, Icons.Outlined.LiveTv, it) }
            val beside = wide && ((state == AiringState.LIVE && !watching) || (state == AiringState.UPCOMING && !onLive))
            if (beside) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state == AiringState.LIVE) watch(Modifier.weight(1f)) else watchChannel(Modifier.weight(1f))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { RecordActions(container, airing, state == AiringState.LIVE, onDismiss) }
            }
            when (state) {
                AiringState.LIVE -> if (!beside && !watching) watch(Modifier.fillMaxWidth())
                AiringState.REPLAY -> if (!watching) {
                    val replay = LocalReplay.current
                    Replay(airing, now) { offset ->
                        onDismiss()
                        replay?.invoke(airing, offset)
                    }
                }
                AiringState.ENDED -> Detail(
                    when {
                        !config.catchup -> stringResource(CoreR.string.replay_off)
                        !channel.hasArchive -> stringResource(CoreR.string.replay_no_catchup)
                        else -> pluralStringResource(CoreR.plurals.replay_too_old, channel.archiveDays, channel.archiveDays)
                    },
                )
                AiringState.UPCOMING -> {}
            }
            if (!beside && (state == AiringState.LIVE || state == AiringState.UPCOMING)) RecordActions(container, airing, state == AiringState.LIVE, onDismiss)
            if (!beside && state != AiringState.LIVE && !onLive) watchChannel(Modifier.fillMaxWidth())
        }
    }
}

/** Whose programme it is, its title, state and times, and how far along it is. */
@Composable
private fun Heading(airing: Airing, state: AiringState, now: Long, wide: Boolean) {
    val (channel, p) = airing
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Logo(channel, Modifier.size(56.dp, 32.dp))
        Detail(channel.name)
    }
    Text(p.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatePill(state)
        Detail(listOf(dayLabel(p.start, LocalConfiguration.current.locales[0]), timeRange(p.start, p.end), durationLabel(p.durationMs)).joinToString("  ·  "), lines = 2)
    }
    if (state != AiringState.LIVE) return
    val left = stringResource(CoreR.string.time_left, minutesLabel(p.minutesLeft(now)))
    if (wide) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LinearProgressIndicator({ p.progress(now) }, Modifier.weight(1f))
        Detail(left)
    } else {
        LinearProgressIndicator({ p.progress(now) }, Modifier.fillMaxWidth())
        Detail(left)
    }
}

@Composable
private fun StatePill(state: AiringState) {
    val c = Theme.colors
    when (state) {
        AiringState.LIVE -> Pill(stringResource(CoreR.string.pill_live), c.danger.copy(alpha = 0.18f), c.danger)
        AiringState.UPCOMING -> Pill(stringResource(CoreR.string.pill_upcoming), c.accentSoft, c.accent)
        AiringState.REPLAY -> Pill(stringResource(CoreR.string.pill_replay), c.accentSoft, c.accent)
        AiringState.ENDED -> Pill(stringResource(CoreR.string.pill_ended), c.tint, c.muted)
    }
}

/** A past programme: Watch asks from where, the start or a time picked on the slider (5 min steps). */
@Composable
private fun Replay(airing: Airing, now: Long, onReplay: (Long) -> Unit) {
    val p = airing.programme
    val last = (minOf(p.end, now) - p.start - MINUTE).coerceAtLeast(0L)
    var offset by remember { mutableLongStateOf(minOf(STEP * 2, last)) }
    var choosing by remember { mutableStateOf(false) }
    // Too short to start anywhere else: it just plays.
    ActionButton(stringResource(CoreR.string.watch), { if (last < STEP) onReplay(0L) else choosing = true }, Icons.Filled.PlayArrow, Modifier.fillMaxWidth())
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { WindowBars(); Text(p.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Detail(timeRange(p.start, p.end))
                SecondaryButton(stringResource(CoreR.string.watch_from_start), { choosing = false; onReplay(0L) }, Icons.Outlined.History, Modifier.fillMaxWidth())
                TimeSlider(offset, 0L, last) { offset = it }
                SecondaryButton(stringResource(CoreR.string.watch_from_time, hhmm(p.start + offset)), { choosing = false; onReplay(offset) }, Icons.Filled.PlayArrow, Modifier.fillMaxWidth())
            }
        },
        confirmButton = { CancelButton(stringResource(CoreR.string.close), { choosing = false }, Icons.Filled.Close) },
    )
}

@Composable
private fun TimeSlider(value: Long, from: Long, to: Long, onChange: (Long) -> Unit) {
    DotSlider(value.toFloat(), { onChange((it / STEP).toLong() * STEP + from % STEP) }, from.toFloat()..to.toFloat())
}

/**
 * Recording, for accounts that may manage it: what is already set for this programme (stop or
 * cancel it), else record now or the whole of it, from a chosen time, or every episode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordActions(container: CoreContainer, airing: Airing, live: Boolean, onDone: () -> Unit) {
    val repo = container.recordings
    val access by repo.access.collectAsStateWithLifecycle()
    if (access != DvrAccess.MANAGE || !repo.available) return
    val data by repo.data.collectAsStateWithLifecycle()
    val (channel, p) = airing
    val existing: Recording? = data.recordings.firstOrNull {
        it.channelId == channel.id && (it.status == RecordingStatus.RECORDING || it.status == RecordingStatus.SCHEDULED) &&
            it.start < p.end && it.end > p.start
    }
    var choosing by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    fun schedule(from: Long?) {
        onDone()
        repo.act(CoreR.string.rec_scheduled_toast) { it.schedule(channel.id, p.start, p.end, p.title, p.description, from) }
    }

    if (existing != null) {
        val recording = existing.status == RecordingStatus.RECORDING
        if (recording) Pill(stringResource(CoreR.string.rec_status_recording), Theme.colors.danger.copy(alpha = 0.18f), Theme.colors.danger)
        else Pill(stringResource(CoreR.string.rec_status_scheduled), Theme.colors.accentSoft, Theme.colors.accent)
        DangerButton(
            stringResource(if (recording) CoreR.string.rec_stop else CoreR.string.rec_cancel), { confirm = true },
            if (recording) Icons.Filled.Stop else Icons.Outlined.EventBusy, Modifier.fillMaxWidth(),
        )
        if (confirm) Confirm(
            title = stringResource(if (recording) CoreR.string.rec_stop_title else CoreR.string.rec_cancel_title),
            message = stringResource(if (recording) CoreR.string.rec_stop_message else CoreR.string.rec_cancel_message),
            confirm = stringResource(if (recording) CoreR.string.rec_stop else CoreR.string.rec_cancel),
            danger = true, icon = if (recording) Icons.Filled.Stop else Icons.Outlined.EventBusy,
            onConfirm = {
                confirm = false
                onDone()
                if (recording) repo.act(CoreR.string.rec_stopped) { it.stop(existing.id) }
                else repo.act(CoreR.string.rec_cancelled) { it.delete(existing.id) }
            },
            onDismiss = { confirm = false },
        )
        return
    }
    // Two steps, as on the TV: Record, then how.
    SecondaryButton(stringResource(if (live) CoreR.string.record else CoreR.string.record_schedule), { choosing = true }, Icons.Outlined.RadioButtonChecked, Modifier.fillMaxWidth())
    if (choosing) RecordDialog(
        airing, live,
        onSchedule = { choosing = false; schedule(it) },
        onEvery = {
            choosing = false
            onDone()
            repo.act(CoreR.string.rec_series_toast) { it.everyEpisode(channel.id, p.title) }
        },
        onDismiss = { choosing = false },
    )
}

/** How to record: from now (or the whole programme), from a chosen time, or every episode. */
@Composable
private fun RecordDialog(airing: Airing, live: Boolean, onSchedule: (Long?) -> Unit, onEvery: () -> Unit, onDismiss: () -> Unit) {
    val (channel, p) = airing
    var picking by remember { mutableStateOf(false) }
    // The chosen time: between now (or the start) and the last minute. It replaces the choices in place.
    val from = remember { (maxOf(p.start, System.currentTimeMillis()) + MINUTE - 1) / MINUTE * MINUTE }
    val to = maxOf(from, p.end - MINUTE)
    var at by remember { mutableLongStateOf(from) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { WindowBars(); Text(p.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Detail("${channel.name} · ${timeRange(p.start, p.end)}")
                if (!picking) {
                    SecondaryButton(
                        stringResource(if (live) CoreR.string.record_from_now else CoreR.string.record_this),
                        { onSchedule(if (live) System.currentTimeMillis() else null) }, Icons.Outlined.RadioButtonChecked, Modifier.fillMaxWidth(),
                    )
                    SecondaryButton(stringResource(CoreR.string.record_from_time), { picking = true }, Icons.Outlined.Schedule, Modifier.fillMaxWidth())
                    SecondaryButton(stringResource(CoreR.string.record_every), onEvery, Icons.Outlined.Repeat, Modifier.fillMaxWidth())
                } else {
                    Detail(stringResource(CoreR.string.record_start_at))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        RoundButton(Icons.Outlined.Remove, "−5 min", { at = (at - STEP).coerceAtLeast(from) }, enabled = at > from)
                        Text(hhmm(at), style = MaterialTheme.typography.headlineMedium)
                        RoundButton(Icons.Outlined.Add, "+5 min", { at = (at + STEP).coerceAtMost(to) }, enabled = at < to)
                    }
                    DotSlider(at.toFloat(), { at = it.toLong() / MINUTE * MINUTE }, from.toFloat()..to.toFloat())
                    SecondaryButton(stringResource(CoreR.string.record), { onSchedule(at) }, Icons.Outlined.RadioButtonChecked, Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            CancelButton(
                stringResource(if (picking) CoreR.string.back else CoreR.string.cancel), { if (picking) picking = false else onDismiss() },
                if (picking) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Filled.Close,
            )
        },
    )
}
