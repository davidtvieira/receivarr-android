package tv.receivarr.mobile.ui

import androidx.compose.material.icons.outlined.Check
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.core.ui.CancelButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import tv.receivarr.app.core.data.WhatsNew
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.core.R as CoreR

private const val PIN_LENGTH = 4

/** Four digits from the number keyboard; [onPin] answers null to accept, else what to say. */
@Composable
fun PinDialog(title: String, subtitle: String?, onPin: (String) -> String?, onDismiss: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { WindowBars(); Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                subtitle?.let { Text(it) }
                OutlinedTextField(
                    pin,
                    { typed ->
                        val digits = typed.filter(Char::isDigit).take(PIN_LENGTH)
                        error = null
                        pin = if (digits.length == PIN_LENGTH) { error = onPin(digits); "" } else digits
                    },
                    Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, isError = error != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {},
        dismissButton = { CancelButton(stringResource(CoreR.string.cancel), onDismiss, Icons.Filled.Close) },
    )
}

/** What the app asks from any page: the parental PIN, a recording with no free stream, an update. */
@Composable
fun Prompts(container: CoreContainer, watching: Boolean, onStopWatching: () -> Unit) {
    val pin by container.parental.request.collectAsStateWithLifecycle()
    pin?.let { request ->
        val wrong = stringResource(CoreR.string.pin_wrong)
        val later = stringResource(CoreR.string.pin_wait)
        PinDialog(
            title = stringResource(CoreR.string.pin_enter),
            subtitle = request.channel?.let { stringResource(CoreR.string.pin_locked_channel, it.name) },
            onPin = {
                val wait = container.parental.waitSeconds() // before this try
                if (container.parental.submit(it)) null else if (wait > 0) later.format(wait) else wrong
            },
            onDismiss = {
                container.parental.cancel()
                if (watching && container.playback.state.value.channel == null) onStopWatching()
            },
        )
    }

    val conflicts = container.recordingConflicts
    val conflict by conflicts.conflict.collectAsStateWithLifecycle()
    conflict?.let { c ->
        val tv by container.tv.data.collectAsStateWithLifecycle()
        val r = c.recording
        AlertDialog(
            // It stays until the viewer picks.
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { WindowBars(); Text(stringResource(CoreR.string.rec_conflict_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(r.title, style = MaterialTheme.typography.titleMedium)
                    Detail(listOfNotNull(tv.channel(r.channelId)?.name, timeRange(r.start, r.end)).joinToString(" · "))
                    Text(stringResource(CoreR.string.rec_conflict_message, c.inUse, c.max))
                    if (watching) ActionButton(stringResource(CoreR.string.rec_conflict_stop_watching), { conflicts.stopWatching(onStopWatching) }, Icons.Outlined.StopCircle, Modifier.fillMaxWidth())
                    ActionButton(stringResource(CoreR.string.rec_conflict_retry), conflicts::retry, Icons.Outlined.Refresh, Modifier.fillMaxWidth())
                    if (container.recordings.canManage) DangerButton(stringResource(CoreR.string.rec_cancel), conflicts::cancel, Icons.Outlined.EventBusy, Modifier.fillMaxWidth())
                    CancelButton(stringResource(CoreR.string.rec_conflict_ignore), conflicts::ignore, Icons.Outlined.HourglassEmpty, Modifier.fillMaxWidth())
                }
            },
            confirmButton = {},
        )
    }

    // Once per sign-in: what an XC password that isn't the Dispatcharr one switches off.
    val passwordWarning by container.session.passwordWarning.collectAsStateWithLifecycle()
    if (passwordWarning) {
        val close = container.session::closePasswordWarning
        AlertDialog(
            onDismissRequest = close,
            title = { WindowBars(); Text(stringResource(CoreR.string.passwords_differ_title)) },
            text = { Text(stringResource(CoreR.string.passwords_differ)) },
            confirmButton = { ActionButton(stringResource(CoreR.string.ok), close, Icons.Outlined.Check) },
        )
        return
    }

    val news by container.whatsNew.open.collectAsStateWithLifecycle()
    if (news && !watching) {
        AlertDialog(
            onDismissRequest = container.whatsNew::close,
            title = { WindowBars(); Text(stringResource(CoreR.string.whats_new_title, WhatsNew.VERSION)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (line in stringArrayResource(CoreR.array.whats_new_mobile)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("•", color = Theme.colors.accent)
                        Text(line)
                    }
                }
            },
            confirmButton = { ActionButton(stringResource(CoreR.string.ok), container.whatsNew::close, Icons.Outlined.Check) },
        )
        return
    }

    val update by container.updates.available.collectAsStateWithLifecycle()
    val dismissed by container.updates.dismissed.collectAsStateWithLifecycle()
    val u = update ?: return
    if (watching || u.id == dismissed) return
    Confirm(
        title = stringResource(CoreR.string.update_title),
        message = stringResource(CoreR.string.update_message),
        confirm = stringResource(CoreR.string.update_install),
        dismiss = stringResource(CoreR.string.update_later),
        onConfirm = {
            container.updates.dismiss(u.id)
            container.toasts.info(CoreR.string.update_downloading)
            container.updates.install()
        },
        onDismiss = { container.updates.dismiss(u.id) },
    )
}
