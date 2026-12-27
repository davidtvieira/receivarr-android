package tv.receivarr.app.ui.recordings

import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.core.R as CoreR
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import tv.receivarr.app.core.data.RecordingConflict
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.ui.components.SubjectBox
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.dialogs.CenterModal
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * A recording is about to start but every stream is in use. It stays (Back does nothing)
 * until the viewer picks: stop watching here (frees a stream), check again, cancel the
 * recording, or let it try anyway. Focus starts on Check again, so a stray OK changes nothing.
 */
@Composable
fun RecordingConflictDialog(
    c: RecordingConflict,
    /** This TV is playing something, so stopping it frees a stream. */
    watching: Boolean,
    onStopWatching: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onIgnore: () -> Unit,
) {
    val first = rememberFocusWhenShown(c.recording.id)
    val r = c.recording
    val channel = appContainer.tv.data.collectAsState().value.channel(r.channelId)?.name
    val manage = appContainer.recordings.canManage
    CenterModal(onDismiss = {}, width = 960) {
        Text(stringResource(CoreR.string.rec_conflict_title), style = Theme.type.h2, color = Theme.colors.danger)
        SubjectBox(r.title, listOfNotNull(channel, timeRange(r.start, r.end)).joinToString(" · "))
        Text(stringResource(CoreR.string.rec_conflict_message, c.inUse, c.max), style = Theme.type.body, color = Theme.colors.muted)
        Row(
            Modifier.fillMaxWidth().padding(top = 20.px),
            horizontalArrangement = Arrangement.spacedBy(16.px, Alignment.End),
        ) {
            CancelButton(stringResource(CoreR.string.rec_conflict_ignore), onIgnore, icon = Icons.Outlined.HourglassEmpty)
            if (manage) DangerButton(stringResource(CoreR.string.rec_cancel), onCancel, icon = Icons.Outlined.EventBusy)
            ActionButton(stringResource(CoreR.string.rec_conflict_retry), onRetry, icon = Icons.Outlined.Refresh, modifier = Modifier.focusRequester(first))
            if (watching) ActionButton(stringResource(CoreR.string.rec_conflict_stop_watching), onStopWatching, icon = Icons.Outlined.StopCircle)
        }
    }
}
