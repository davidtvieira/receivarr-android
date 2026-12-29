package tv.receivarr.app.ui.settings

import androidx.compose.foundation.layout.PaddingValues
import tv.receivarr.app.core.ui.SaveBar
import androidx.compose.material.icons.outlined.ContentCopy
import android.content.ClipboardManager
import android.content.ClipData
import tv.receivarr.app.core.data.CrashReports
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.runtime.collectAsState
import tv.receivarr.app.core.ui.clearHint
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.ui.components.ConfirmDialog
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.ui.components.TopBar
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.px
import tv.receivarr.app.core.screen.LocalSettingsDraft
import tv.receivarr.app.core.screen.SettingsDraft
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.launch

/**
 * Settings, grouped on cards: servers, look, channels and guide, player, parental lock,
 * clear what was learned, About.
 */
@Composable
fun SettingsScreen(entry: FocusRequester, onAbout: () -> Unit) {
    val container = appContainer
    val context = LocalContext.current
    val crash = remember { CrashReports.read(context.filesDir) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmTidy by remember { mutableStateOf(false) }
    val unused by container.unusedCategories.collectAsState(emptyList())
    // The server addresses asked in a modal; its opening count gives each one a fresh form.

    // Choices wait here for Save. Back goes to the button first, wherever the focus is; again, it leaves them.
    val draft = remember { SettingsDraft() }
    val saveFocus = remember { FocusRequester() }
    var onSave by remember { mutableStateOf(false) }
    BackHandler(draft.dirty && !onSave) { saveFocus.requestFocus() }

    CompositionLocalProvider(LocalSettingsDraft provides draft) {
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(CoreR.string.nav_settings))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Safe.horizontal).padding(bottom = 48.px).width(1400.px),
            verticalArrangement = Arrangement.spacedBy(12.px),
        ) {
            if (container.session.servers?.simple == true) ListSection(entry)
            else ServerSection(entry)
            LookSection()
            DataSection()
            PlayerSection()
            ParentalSection()
            SettingsSection(stringResource(CoreR.string.settings_learning)) {
                Setting(stringResource(CoreR.string.settings_clear_title), stringResource(clearHint(container.session.companion != null))) {
                    DangerButton(stringResource(CoreR.string.settings_clear), { confirmClear = true }, icon = Icons.Outlined.DeleteSweep)
                }
                SettingDivider()
                Setting(
                    stringResource(CoreR.string.unused_cats_title),
                    if (unused.isEmpty()) stringResource(CoreR.string.unused_cats_none) else stringResource(CoreR.string.unused_cats_some, unused.size),
                ) {
                    DangerButton(stringResource(CoreR.string.unused_cats_clear), { if (unused.isNotEmpty()) confirmTidy = true }, icon = Icons.Outlined.DeleteSweep, enabled = unused.isNotEmpty())
                }
            }
            SettingsSection(stringResource(CoreR.string.nav_about)) {
                val checking by container.updates.checking.collectAsState()
                Setting(stringResource(CoreR.string.settings_version, container.updates.version), stringResource(CoreR.string.settings_update_desc)) {
                    ActionButton(stringResource(CoreR.string.update_check), { container.updates.checkNow() }, icon = Icons.Outlined.SystemUpdate, loading = checking)
                }
                SettingDivider()
                Setting(stringResource(CoreR.string.whats_new), stringResource(CoreR.string.whats_new_desc)) {
                    ActionButton(stringResource(CoreR.string.whats_new_show), container.whatsNew::show, icon = Icons.Outlined.NewReleases)
                }
                if (crash != null) {
                    SettingDivider()
                    Setting(stringResource(CoreR.string.crash_title), stringResource(CoreR.string.crash_desc)) {
                        ActionButton(stringResource(CoreR.string.crash_copy), {
                            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Receivarr crash", crash))
                            container.toasts.info(CoreR.string.crash_copied)
                        }, icon = Icons.Outlined.ContentCopy)
                    }
                }
                SettingDivider()
                Setting(stringResource(CoreR.string.settings_about_title), stringResource(CoreR.string.about_tagline)) {
                    ActionButton(stringResource(CoreR.string.nav_about), onAbout, icon = Icons.Outlined.Info)
                }
            }
        }
        // Either button takes the bar away: the focus moves off it first.
        SaveBar(
            draft.dirty,
            onDiscard = { entry.requestFocus(); draft.discard() },
            onSave = { entry.requestFocus(); container.scope.launch { container.save(draft) } },
            modifier = Modifier.width(1400.px + Safe.horizontal * 2),
            around = PaddingValues(start = Safe.horizontal, end = Safe.horizontal, top = 12.px, bottom = 27.px),
            save = Modifier.focusRequester(saveFocus).onFocusChanged { onSave = it.isFocused },
        )
    }
    }

    if (confirmTidy) {
        ConfirmDialog(
            title = stringResource(CoreR.string.unused_cats_ask),
            message = stringResource(CoreR.string.unused_cats_message, unused.joinToString()),
            confirm = stringResource(CoreR.string.unused_cats_clear),
            dismiss = stringResource(CoreR.string.cancel),
            danger = true,
            onConfirm = {
                // The button this came from is off now: the focus goes back to the top of the page.
                entry.requestFocus()
                container.clearCategories(unused)
                confirmTidy = false
            },
            onDismiss = { confirmTidy = false },
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(CoreR.string.settings_clear),
            message = stringResource(clearHint(container.session.companion != null)),
            confirm = stringResource(CoreR.string.settings_clear),
            dismiss = stringResource(CoreR.string.cancel),
            danger = true,
            onConfirm = {
                container.clearHistory()
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
        )
    }
}
