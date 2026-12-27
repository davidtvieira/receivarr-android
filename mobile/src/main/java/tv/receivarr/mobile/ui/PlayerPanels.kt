package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.Chip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.player.TrackOption
import tv.receivarr.app.core.player.trackLabel
import tv.receivarr.core.R as CoreR

/** Audio and subtitle choice. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TracksSheet(container: CoreContainer, onDismiss: () -> Unit) {
    val playback = container.playback
    val tracks by playback.tracks.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismiss) {
        WindowBars()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fun pick(t: TrackOption) { playback.selectTrack(t); onDismiss() }
            if (tracks.audio.isNotEmpty()) {
                SectionTitle(stringResource(CoreR.string.tracks_audio))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tracks.audio.forEachIndexed { i, t -> Chip(trackLabel(t, i), t.selected, { pick(t) }) }
                }
            }
            if (tracks.text.isNotEmpty()) {
                SectionTitle(stringResource(CoreR.string.tracks_subtitles))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(stringResource(CoreR.string.tracks_off), !tracks.subtitlesOn, { playback.subtitlesOff(); onDismiss() })
                    tracks.text.forEachIndexed { i, t -> Chip(trackLabel(t, i), t.selected, { pick(t) }) }
                }
            }
        }
    }
}

/** Settings' sleep timer: this long without a touch, it asks; no answer in a minute stops. */
@Composable
internal fun SleepTimer(container: CoreContainer, input: Int, channelId: String?, onKeep: () -> Unit, onStop: () -> Unit) {
    val minutes by container.settings.sleepMinutes.collectAsStateWithLifecycle(0)
    var asking by remember { mutableStateOf(false) }
    var left by remember { mutableIntStateOf(60) }
    LaunchedEffect(input, minutes, channelId) {
        asking = false
        if (minutes <= 0 || channelId == null) return@LaunchedEffect
        delay(minutes * 60_000L)
        asking = true
        for (s in 60 downTo 1) {
            left = s
            delay(1_000)
        }
        asking = false
        onStop()
    }
    if (asking) Confirm(
        stringResource(CoreR.string.sleep_title), stringResource(CoreR.string.sleep_message, left), stringResource(CoreR.string.sleep_stop),
        dismiss = stringResource(CoreR.string.sleep_keep),
        onConfirm = { asking = false; onStop() }, onDismiss = { asking = false; onKeep() },
    )
}
