package tv.receivarr.app.ui

import tv.receivarr.core.R as CoreR
import androidx.compose.material.icons.outlined.Check
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import tv.receivarr.app.ui.dialogs.CenterModal
import tv.receivarr.app.ui.theme.Theme
import androidx.activity.compose.LocalActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Download
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import tv.receivarr.app.core.data.WhatsNew
import tv.receivarr.app.ui.theme.px
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.tv.material3.Text
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.ui.components.ConfirmDialog
import tv.receivarr.app.ui.components.PinDialog
import tv.receivarr.app.core.model.state
import tv.receivarr.app.ui.recordings.RecordingConflictDialog

/*
 * What the app asks from any page, over whatever is showing.
 */

/** Back on Home: leave the app? */
@Composable
internal fun ExitDialog(onStay: () -> Unit) {
    val activity = LocalActivity.current
    ConfirmDialog(
        title = stringResource(CoreR.string.exit_title),
        message = stringResource(CoreR.string.exit_message),
        confirm = stringResource(CoreR.string.exit_confirm),
        confirmIcon = Icons.AutoMirrored.Outlined.ExitToApp,
        dismiss = stringResource(CoreR.string.exit_dismiss),
        onConfirm = { activity?.finish() },
        modal = true,
        onDismiss = onStay,
    )
}

/** Signed in with an XC password that isn't the Dispatcharr one: what that switches off. Once per sign-in. */
@Composable
internal fun PasswordWarning() {
    val session = appContainer.session
    val open by session.passwordWarning.collectAsState()
    if (!open) return
    CenterModal(session::closePasswordWarning, 760) {
        Text(stringResource(CoreR.string.passwords_differ_title), style = Theme.type.h2, color = Theme.colors.text)
        Text(stringResource(CoreR.string.passwords_differ), style = Theme.type.body, color = Theme.colors.muted)
        ActionButton(stringResource(CoreR.string.ok), session::closePasswordWarning, icon = Icons.Outlined.Check, modifier = Modifier.align(Alignment.End))
    }
}

/** Once after an update, and from Settings ([hidden]: not now). */
@Composable
internal fun WhatsNewDialog(hidden: Boolean) {
    val news = appContainer.whatsNew
    val open by news.open.collectAsState()
    if (!open || hidden) return
    CenterModal(news::close, 900) {
        Text(stringResource(CoreR.string.whats_new_title, WhatsNew.VERSION), style = Theme.type.h2, color = Theme.colors.text)
        for (line in stringArrayResource(CoreR.array.whats_new_tv)) Row(horizontalArrangement = Arrangement.spacedBy(16.px)) {
            Text("•", style = Theme.type.body, color = Theme.colors.accent)
            Text(line, style = Theme.type.body, color = Theme.colors.text)
        }
        ActionButton(stringResource(CoreR.string.ok), news::close, icon = Icons.Outlined.Check, modifier = Modifier.align(Alignment.End))
    }
}

/** A newer version of the app: offered once per session ([hidden]: not now). */
@Composable
internal fun UpdateOffer(hidden: Boolean) {
    val container = appContainer
    val update by container.updates.available.collectAsState()
    val dismissed by container.updates.dismissed.collectAsState()
    val offer = update ?: return
    if (offer.id == dismissed || hidden) return
    ConfirmDialog(
        title = stringResource(CoreR.string.update_title),
        message = stringResource(CoreR.string.update_message),
        confirm = stringResource(CoreR.string.update_install),
        confirmIcon = Icons.Outlined.Download,
        dismiss = stringResource(CoreR.string.update_later),
        onConfirm = {
            container.updates.dismiss(offer.id)
            container.toasts.info(CoreR.string.update_downloading)
            container.updates.install()
        },
        onDismiss = { container.updates.dismiss(offer.id) },
        modal = true,
    )
}

/** A recording about to start with every stream in use: asks until the viewer decides. */
@Composable
internal fun ConflictPrompt(watching: Boolean, onStoppedWatching: () -> Unit) {
    val conflicts = appContainer.recordingConflicts
    val conflict by conflicts.conflict.collectAsState()
    conflict?.let {
        RecordingConflictDialog(
            it,
            watching = watching,
            onStopWatching = { conflicts.stopWatching(onStoppedWatching) },
            onRetry = conflicts::retry,
            onCancel = conflicts::cancel,
            onIgnore = conflicts::ignore,
        )
    }
}

/**
 * Parental lock: a locked channel asks for the PIN (over the player, if it's open).
 * [onNothingPlaying]: cancelled with nothing playing, so the player closes again.
 */
@Composable
internal fun PinPrompt(onNothingPlaying: () -> Unit) {
    val container = appContainer
    val request by container.parental.request.collectAsState()
    request?.let { r ->
        val wrong = stringResource(CoreR.string.pin_wrong)
        val later = stringResource(CoreR.string.pin_wait)
        PinDialog(
            title = stringResource(CoreR.string.pin_enter),
            subtitle = r.channel?.let { stringResource(CoreR.string.pin_locked_channel, it.name) },
            onPin = {
                val wait = container.parental.waitSeconds() // before this try
                if (container.parental.submit(it)) null else if (wait > 0) later.format(wait) else wrong
            },
            onDismiss = {
                container.parental.cancel()
                if (container.playback.state.value.channel == null) onNothingPlaying()
            },
        )
    }
}
