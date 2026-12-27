package tv.receivarr.app.ui.recordings

import tv.receivarr.app.core.player.RecordingToPlay
import tv.receivarr.app.core.data.Pending
import tv.receivarr.app.core.ui.rememberNow
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.ui.components.TopBar
import tv.receivarr.app.ui.dialogs.SectionTitle
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * Recordings: recording now (Watch live, Stop), scheduled (Cancel), every episode
 * (Stop series), recorded (Play, Delete). View-only access hides every change.
 */
@Composable
fun RecordingsScreen(onPlay: (Channel, List<Channel>) -> Unit, onPlayRecording: (RecordingToPlay) -> Unit, entry: FocusRequester) {
    val container = appContainer
    val repo = container.recordings
    val data by repo.data.collectAsState()
    val tv by container.tv.data.collectAsState()
    val now by rememberNow(15_000)
    val manage = repo.canManage
    var pending by remember { mutableStateOf<Pending?>(null) }

    DisposableEffect(Unit) {
        repo.fast.value = true
        onDispose { repo.fast.value = false }
    }

    // The viewer's own recordings by state; everything else (series rules, other viewers, made
    // in Dispatcharr itself) on a line of its own at the end.
    val (own, others) = data.recordings.partition { it.mine }
    val live = own.filter { it.status == RecordingStatus.RECORDING }
    val scheduled = own.filter { it.status == RecordingStatus.SCHEDULED }.sortedBy { it.start }
    val done = own.filter { it.status != RecordingStatus.RECORDING && it.status != RecordingStatus.SCHEDULED }
    val otherOrder = others.sortedWith(compareBy<Recording> {
        when (it.status) { RecordingStatus.RECORDING -> 0; RecordingStatus.SCHEDULED -> 1; else -> 2 }
    }.thenByDescending { it.start })
    var first = true
    fun takeEntry(): Modifier = if (first) Modifier.focusRequester(entry).also { first = false } else Modifier

    // After a stop / cancel / delete the focused row goes away with the next refresh and the
    // focus with it: then it goes to the page's first button (or the empty note).
    var pageFocused by remember { mutableStateOf(false) }
    var refocusUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(data) {
        if (System.currentTimeMillis() > refocusUntil) return@LaunchedEffect
        delay(50) // let the list settle
        if (pageFocused) return@LaunchedEffect
        repeat(20) {
            if (runCatching { entry.requestFocus() }.getOrDefault(false)) { refocusUntil = 0L; return@LaunchedEffect }
            delay(100)
        }
    }

    Column(Modifier.fillMaxSize().onFocusChanged { pageFocused = it.hasFocus }) {
        TopBar(stringResource(CoreR.string.nav_recordings)) {
            data.storage?.let { StorageMeter(it) }
        }
        if (data.loaded && data.recordings.isEmpty() && data.series.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 160.px), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.RadioButtonChecked, null, tint = Theme.colors.muted, modifier = Modifier.size(56.px))
                // Focusable, so the page always has somewhere for the focus to be.
                Text(stringResource(CoreR.string.rec_empty_title), style = Theme.type.h3, color = Theme.colors.text, modifier = Modifier.padding(top = 20.px).focusRequester(entry).focusable())
                Text(stringResource(CoreR.string.rec_empty_hint), style = Theme.type.body, color = Theme.colors.muted)
            }
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize().focusProperties { canFocus = false },
            contentPadding = PaddingValues(start = Safe.horizontal, end = Safe.horizontal, bottom = 48.px),
            verticalArrangement = Arrangement.spacedBy(12.px),
        ) {
            fun section(title: Int, key: String, list: List<Recording>) {
                if (list.isEmpty()) return
                item { SectionTitle(stringResource(title)) }
                items(list, key = { "$key${it.id}" }) { r ->
                    val ch = tv.channel(r.channelId)
                    RecordingRow(r, ch, now) {
                        RecordingActions(
                            r, ch, manage, entryModifier = ::takeEntry,
                            onWatch = { onPlay(it, tv.channels) },
                            onPlayFile = onPlayRecording,
                            onAsk = { pending = it },
                        )
                    }
                }
            }
            section(CoreR.string.rec_now, "l", live)
            section(CoreR.string.rec_scheduled, "s", scheduled)
            if (data.series.isNotEmpty()) item { SectionTitle(stringResource(CoreR.string.rec_series)) }
            items(data.series, key = { "r${it.tvgId}${it.title}" }) { series ->
                SeriesRow(series, tv.channel(series.channelId)) {
                    if (manage) DangerButton(stringResource(CoreR.string.rec_stop), { pending = Pending.StopSeries(series) }, icon = Icons.Filled.Stop, modifier = takeEntry())
                }
            }
            section(CoreR.string.rec_recorded, "d", done)
            section(CoreR.string.rec_others, "o", otherOrder)
        }
    }

    pending?.let { p -> RecordingConfirm(p, onDone = { pending = null; refocusUntil = System.currentTimeMillis() + 15_000 }) }
}
