package tv.receivarr.app.ui.settings

import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Password
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.ui.components.PinDialog
import tv.receivarr.app.ui.theme.px

/** Setting a PIN: typing it, then again to be sure. */
private enum class PinStep { NEW, REPEAT }

/** The parental PIN, which channels need it, and unlocking them all for a while. */
@Composable
internal fun ParentalSection() {
    val container = appContainer
    // Setting a new PIN asks twice; the first entry waits in newPin.
    var pinStep by remember { mutableStateOf<PinStep?>(null) }
    var newPin by remember { mutableStateOf("") }
    var pickLocked by remember { mutableStateOf(false) }
    val pinHash by container.parental.pinHash.collectAsState()
    val locked by container.parental.locked.collectAsState()
    val allUnlocked by container.parental.allUnlocked.collectAsState()

    SettingsSection(stringResource(CoreR.string.settings_parental)) {
        Setting(
            stringResource(CoreR.string.settings_pin_title),
            stringResource(if (pinHash == null) CoreR.string.settings_pin_none else CoreR.string.settings_pin_desc),
        ) {
            if (pinHash == null) {
                ActionButton(stringResource(CoreR.string.pin_set), { pinStep = PinStep.NEW }, icon = Icons.Outlined.Lock)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(14.px)) {
                    ActionButton(stringResource(CoreR.string.pin_change), { container.parental.ask { pinStep = PinStep.NEW } }, icon = Icons.Outlined.Password)
                    ActionButton(
                        stringResource(CoreR.string.pin_remove),
                        {
                        container.parental.ask {
                            container.parental.setPin(null)
                            container.toasts.info(CoreR.string.pin_removed)
                        }
                    },
                        icon = Icons.Outlined.LockOpen,
                    )
                }
            }
        }
        if (pinHash != null) {
            SettingDivider()
            Setting(stringResource(CoreR.string.settings_locked_title), pluralStringResource(CoreR.plurals.settings_locked_desc, locked.size, locked.size)) {
                ActionButton(stringResource(CoreR.string.locked_pick), { container.parental.ask { pickLocked = true } }, icon = Icons.Outlined.Checklist)
            }
            SettingDivider()
            // Until the app is closed: then every locked channel asks again.
            Setting(
                stringResource(CoreR.string.settings_unlock_title),
                stringResource(if (allUnlocked) CoreR.string.settings_unlock_on else CoreR.string.settings_unlock_desc),
            ) {
                if (allUnlocked) {
                    ActionButton(stringResource(CoreR.string.lock_again), { container.parental.relock() }, icon = Icons.Outlined.Lock)
                } else {
                    ActionButton(stringResource(CoreR.string.unlock_all), { container.parental.ask { container.parental.unlockAll() } }, icon = Icons.Outlined.LockOpen)
                }
            }
        }
    }

    pinStep?.let { step ->
        val mismatch = stringResource(CoreR.string.pin_mismatch)
        PinDialog(
            title = stringResource(if (step == PinStep.NEW) CoreR.string.pin_new else CoreR.string.pin_repeat),
            subtitle = null,
            onPin = { pin ->
                when {
                    step == PinStep.NEW -> { newPin = pin; pinStep = PinStep.REPEAT; null }
                    pin == newPin -> {
                        container.parental.setPin(pin)
                        container.toasts.info(CoreR.string.pin_saved)
                        pinStep = null
                        null
                    }
                    else -> { pinStep = PinStep.NEW; mismatch }
                }
            },
            onDismiss = { pinStep = null },
        )
    }
    if (pickLocked) LockedChannelsPanel(onDismiss = { pickLocked = false })
}
