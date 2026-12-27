package tv.receivarr.app.ui.settings

import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.ui.components.ConfirmDialog
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.outlined.DeleteOutline
import tv.receivarr.core.R as CoreR
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.ui.appContainer

/** What the app is connected to. Nothing is changed here: to change it, the connection is removed. */
@Composable
internal fun ServerSection(entry: FocusRequester) {
    val container = appContainer
    val servers by container.settings.servers.collectAsState(container.session.servers)
    var confirm by remember { mutableStateOf(false) }
    SettingsSection(stringResource(CoreR.string.settings_servers)) {
        Setting(stringResource(CoreR.string.settings_dispatcharr_title), servers?.dispatcharr.orEmpty()) {}
        SettingDivider()
        val off = stringResource(CoreR.string.off)
        val companion = servers?.companion?.let { if (servers?.useCompanion == true) it else "$it · $off" }
        Setting(stringResource(CoreR.string.settings_companion_title), companion ?: stringResource(CoreR.string.settings_companion_none)) {}
        SettingDivider()
        TailscaleInfo()
        SettingDivider()
        ConnectionSetting(Modifier.focusRequester(entry))
        SettingDivider()
        Setting(stringResource(CoreR.string.connection_remove), stringResource(CoreR.string.connection_remove_desc)) {
            DangerButton(stringResource(CoreR.string.connection_remove_action), { confirm = true }, icon = Icons.Outlined.DeleteOutline)
        }
    }
    if (confirm) {
        ConfirmDialog(
            title = stringResource(CoreR.string.connection_remove),
            message = stringResource(CoreR.string.connection_remove_desc),
            confirm = stringResource(CoreR.string.connection_remove_action),
            dismiss = stringResource(CoreR.string.cancel),
            danger = true,
            onConfirm = { confirm = false; container.session.removeConnection() },
            onDismiss = { confirm = false },
        )
    }
}
