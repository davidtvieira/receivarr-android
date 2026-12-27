package tv.receivarr.app.ui.details

import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.AiringState
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.util.MINUTE_MS
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.SecondaryButton
import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.ui.components.ConfirmDialog
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.ui.components.LocalPanelClose
import tv.receivarr.app.ui.components.Pill
import tv.receivarr.app.ui.components.ProgressBar
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.dialogs.CenterModal
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

private const val STEP = 5 * MINUTE_MS

/**
 * The programme dialog's recording actions, for viewers who may manage recordings and
 * only for programmes on now or coming up. With a recording already set for it: its
 * state and Stop / Cancel (asks first); otherwise a Record button opening [RecordDialog].
 */
@Composable
fun RecordActions(
    airing: Airing,
    state: AiringState,
    modifier: Modifier = Modifier,
) {
    val repo = appContainer.recordings
    if (state != AiringState.LIVE && state != AiringState.UPCOMING) return
    if (!repo.available || !repo.canManage) return
    val data by repo.data.collectAsState()
    val p = airing.programme
    val existing = data.recordings.firstOrNull {
        it.channelId == airing.channel.id &&
            (it.status == RecordingStatus.RECORDING || it.status == RecordingStatus.SCHEDULED) &&
            it.start < p.end && it.end > p.start
    }
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val c = Theme.colors
    // Once a recording is set, stopped or cancelled, the panel these buttons are in closes too.
    val closePanel = LocalPanelClose.current ?: {}

    if (existing == null) {
        SecondaryButton(
            stringResource(if (state == AiringState.LIVE) CoreR.string.record else CoreR.string.record_schedule),
            { menu = true },
            icon = Icons.Outlined.RadioButtonChecked,
            modifier = modifier,
        )
    } else {
        val recording = existing.status == RecordingStatus.RECORDING
        if (recording) Pill(stringResource(CoreR.string.rec_status_recording), c.danger.copy(alpha = 0.18f), c.danger, dot = c.danger)
        else Pill(stringResource(CoreR.string.rec_status_scheduled), c.accentSoft, c.accent)
        DangerButton(stringResource(if (recording) CoreR.string.rec_stop else CoreR.string.rec_cancel), { confirm = true }, icon = if (recording) Icons.Filled.Stop else Icons.Outlined.EventBusy, modifier = modifier)
    }
    if (confirm && existing != null) {
        val recording = existing.status == RecordingStatus.RECORDING
        ConfirmDialog(
            title = stringResource(if (recording) CoreR.string.rec_stop_title else CoreR.string.rec_cancel_title),
            subject = existing.title,
            detail = airing.channel.name,
            message = stringResource(if (recording) CoreR.string.rec_stop_message else CoreR.string.rec_cancel_message),
            confirm = stringResource(if (recording) CoreR.string.rec_stop else CoreR.string.rec_cancel),
            dismiss = stringResource(CoreR.string.cancel),
            danger = true,
            onConfirm = {
                confirm = false
                closePanel()
                if (recording) repo.act(CoreR.string.rec_stopped) { it.stop(existing.id) }
                else repo.act(CoreR.string.rec_cancelled) { it.delete(existing.id) }
            },
            onDismiss = { confirm = false },
        )
    }
    if (menu) RecordDialog(airing, live = state == AiringState.LIVE, onDismiss = { menu = false }, onDone = { menu = false; closePanel() })
}

/**
 * How to record: from now (or the whole programme when it hasn't started), from a
 * chosen time, or every episode. The chosen-time step replaces the menu in place.
 */
@Composable
private fun RecordDialog(airing: Airing, live: Boolean, onDismiss: () -> Unit, onDone: () -> Unit) {
    val repo = appContainer.recordings
    val p = airing.programme
    val ch = airing.channel.id
    var picking by remember { mutableStateOf(false) }

    fun schedule(from: Long?) {
        onDone()
        repo.act(CoreR.string.rec_scheduled_toast) { it.schedule(ch, p.start, p.end, p.title, p.description, from) }
    }

    CenterModal(onDismiss, width = 820) {
        Text(p.title, style = Theme.type.h2, color = Theme.colors.text, maxLines = 2)
        Text("${airing.channel.name} · ${timeRange(p.start, p.end)}", style = Theme.type.body, color = Theme.colors.muted)
        if (!picking) {
            val first = rememberFocusWhenShown()
            Column(Modifier.padding(top = 20.px), verticalArrangement = Arrangement.spacedBy(14.px)) {
                SecondaryButton(
                    stringResource(if (live) CoreR.string.record_from_now else CoreR.string.record_this),
                    { schedule(if (live) System.currentTimeMillis() else null) },
                    icon = Icons.Outlined.RadioButtonChecked,
                    modifier = Modifier.fillMaxWidth().focusRequester(first),
                )
                SecondaryButton(stringResource(CoreR.string.record_from_time), { picking = true }, icon = Icons.Outlined.Schedule, modifier = Modifier.fillMaxWidth())
                SecondaryButton(
                    stringResource(CoreR.string.record_every),
                    {
                        onDone()
                        repo.act(CoreR.string.rec_series_toast) { it.everyEpisode(ch, p.title) }
                    },
                    icon = Icons.Outlined.Repeat,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            TimePicker(start = p.start, end = p.end, onRecord = ::schedule, onBack = { picking = false })
        }
    }
}

/**
 * A clock time between now (or the programme's start) and its last minute.
 * Left / Right move it by 5 minutes; the bar shows where it falls in the programme.
 */
@Composable
private fun TimePicker(start: Long, end: Long, onRecord: (Long) -> Unit, onBack: () -> Unit) {
    val lo = remember { (maxOf(start, System.currentTimeMillis()) + MINUTE_MS - 1) / MINUTE_MS * MINUTE_MS }
    val hi = maxOf(lo, end - MINUTE_MS)
    var at by remember { mutableLongStateOf(lo) }
    val focus = rememberFocusWhenShown()
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val c = Theme.colors

    Column(Modifier.padding(top = 20.px), verticalArrangement = Arrangement.spacedBy(18.px)) {
        Text(stringResource(CoreR.string.record_start_at), style = Theme.type.body, color = c.textDim)
        Row(
            Modifier
                .fillMaxWidth()
                .border(2.px, if (focused) c.text else c.border, Radii.card)
                .background(c.tint, Radii.card)
                .padding(vertical = 18.px)
                .focusRequester(focus)
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (e.key) {
                        Key.DirectionLeft -> { at = (at - STEP).coerceAtLeast(lo); true }
                        Key.DirectionRight -> { at = (at + STEP).coerceAtMost(hi); true }
                        Key.DirectionCenter, Key.Enter -> { onRecord(at); true }
                        else -> false
                    }
                }
                .focusable(interactionSource = source),
            horizontalArrangement = Arrangement.spacedBy(40.px, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, null, Modifier.size(48.px), tint = if (at > lo) c.text else c.border)
            Text(hhmm(at), style = Theme.type.display, color = c.text)
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(48.px), tint = if (at < hi) c.text else c.border)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
            Text(hhmm(start), style = Theme.type.body, color = c.muted)
            ProgressBar(((at - start).toFloat() / (end - start)).coerceIn(0f, 1f), Modifier.weight(1f), height = 5)
            Text(hhmm(end), style = Theme.type.body, color = c.muted)
        }
        Text(stringResource(CoreR.string.record_time_hint), style = Theme.type.body, color = c.muted)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.px, Alignment.End)) {
            CancelButton(stringResource(CoreR.string.back), onBack, icon = Icons.Outlined.ChevronLeft)
            SecondaryButton(stringResource(CoreR.string.record), { onRecord(at) }, icon = Icons.Outlined.RadioButtonChecked)
        }
    }
}
