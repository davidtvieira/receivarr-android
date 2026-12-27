package tv.receivarr.app.ui.settings

import tv.receivarr.core.R as CoreR
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import java.net.URI
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.ui.components.ConfirmDialog
import tv.receivarr.app.core.ui.DangerButton

/** Simple mode has no account page: the list in use and what its provider says about it sit here. */
@Composable
internal fun ListSection(entry: FocusRequester) {
    val container = appContainer
    val scope = rememberCoroutineScope()
    val account by container.session.account.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    val host = runCatching { URI(container.session.servers?.dispatcharr.orEmpty()).host }.getOrNull().orEmpty()
    SettingsSection(stringResource(CoreR.string.list_title)) {
        Setting(container.session.credentials?.username.orEmpty(), host) {
            ActionButton(
                stringResource(CoreR.string.account_refresh),
                { scope.launch { container.session.refreshAccount() } },
                icon = Icons.Outlined.Refresh,
                modifier = Modifier.focusRequester(entry),
            )
        }
        account?.takeIf { it.maxConnections > 0 }?.let {
            SettingDivider()
            Setting(stringResource(CoreR.string.list_streams), "${it.activeConnections} / ${it.maxConnections}") {}
        }
        account?.expires?.let {
            SettingDivider()
            Setting(stringResource(CoreR.string.list_expires), DateFormat.getDateInstance(DateFormat.LONG).format(Date(it))) {}
        }
        SettingDivider()
        Setting(stringResource(CoreR.string.list_remove), stringResource(CoreR.string.list_remove_message)) {
            DangerButton(stringResource(CoreR.string.list_remove), { confirm = true }, icon = Icons.Outlined.DeleteOutline)
        }
        SettingDivider()
        TailscaleInfo()
    }
    if (confirm) {
        ConfirmDialog(
            title = stringResource(CoreR.string.list_remove_title),
            message = stringResource(CoreR.string.list_remove_message),
            confirm = stringResource(CoreR.string.list_remove),
            dismiss = stringResource(CoreR.string.cancel),
            danger = true,
            onConfirm = { confirm = false; container.session.signOut() },
            onDismiss = { confirm = false },
        )
    }
}
