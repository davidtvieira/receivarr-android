package tv.receivarr.app.ui.recordings

import tv.receivarr.app.core.player.RecordingToPlay
import tv.receivarr.app.core.data.Pending
import tv.receivarr.core.R as CoreR
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.DangerButton

/**
 * A recording's buttons, by where it is: on now (Watch live, Stop), scheduled (Cancel), done
 * (Play, Delete). Changes only for [manage]rs. [entryModifier]: the page's first button takes
 * the page's entry focus.
 */
@Composable
internal fun RecordingActions(
    r: Recording,
    channel: Channel?,
    manage: Boolean,
    entryModifier: () -> Modifier,
    onWatch: (Channel) -> Unit,
    onPlayFile: (RecordingToPlay) -> Unit,
    onAsk: (Pending) -> Unit,
) {
    val container = appContainer
    when (r.status) {
        RecordingStatus.RECORDING -> {
            if (channel != null) ActionButton(stringResource(CoreR.string.watch_live), { onWatch(channel) }, icon = Icons.Filled.PlayArrow, modifier = entryModifier())
            if (manage) DangerButton(stringResource(CoreR.string.rec_stop), { onAsk(Pending.Stop(r)) }, icon = Icons.Filled.Stop, modifier = entryModifier())
        }
        RecordingStatus.SCHEDULED ->
            if (manage) DangerButton(stringResource(CoreR.string.rec_cancel), { onAsk(Pending.Cancel(r)) }, icon = Icons.Outlined.EventBusy, modifier = entryModifier())
        else -> {
            val url = container.recordings.fileUrl(r.id)
            if (r.hasFile && channel != null && url != null) {
                // In the recordings player; a locked channel's recording asks for the PIN first.
                ActionButton(
                    stringResource(CoreR.string.play),
                    {
                        container.parental.guard(channel) {
                            onPlayFile(RecordingToPlay(url, r.title, channel, r.actualFrom ?: r.start, r.actualTo ?: r.end))
                        }
                    },
                    icon = Icons.Filled.PlayArrow,
                    modifier = entryModifier(),
                )
            }
            if (manage) DangerButton(stringResource(CoreR.string.rec_delete), { onAsk(Pending.Delete(r)) }, icon = Icons.Outlined.Delete, modifier = entryModifier())
        }
    }
}
