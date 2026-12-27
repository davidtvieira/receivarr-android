package tv.receivarr.app.ui.recordings

import tv.receivarr.app.core.data.Pending
import tv.receivarr.core.R as CoreR
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.data.RecordingsRepository
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.SeriesRule
import tv.receivarr.app.core.net.RecordingsClient
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.components.ConfirmDialog

@Composable
internal fun RecordingConfirm(p: Pending, onDone: () -> Unit) {
    val container = appContainer
    ConfirmDialog(
        title = stringResource(p.title),
        subject = p.name,
        detail = container.tv.data.collectAsState().value.channel(p.channelId)?.name,
        message = stringResource(p.message),
        confirm = stringResource(p.confirm),
        dismiss = stringResource(CoreR.string.cancel),
        danger = true,
        confirmIcon = p.icon,
        onConfirm = {
            onDone()
            p.run(container.recordings)
        },
        onDismiss = onDone,
    )
}

private val Pending.icon: ImageVector
    get() = when (this) {
        is Pending.Stop, is Pending.StopSeries -> Icons.Filled.Stop
        is Pending.Cancel -> Icons.Outlined.EventBusy
        is Pending.Delete -> Icons.Outlined.Delete
    }
