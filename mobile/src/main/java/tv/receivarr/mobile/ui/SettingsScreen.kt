package tv.receivarr.mobile.ui

import androidx.compose.foundation.layout.PaddingValues
import tv.receivarr.app.core.ui.SaveBar
import tv.receivarr.app.core.data.DEFAULT_STEP_S
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.GuideRefreshButton
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.core.ui.RoundButton
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.SystemUpdate
import tv.receivarr.app.core.data.sayConnection
import androidx.compose.foundation.isSystemInDarkTheme
import tv.receivarr.app.core.data.CrashReports
import android.content.ClipboardManager
import android.content.ClipData
import java.text.DateFormat
import java.net.URI
import tv.receivarr.app.core.ui.clearHint
import tv.receivarr.app.core.ui.decoderLabel
import tv.receivarr.app.core.data.VideoDecoder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.data.Accent
import tv.receivarr.app.core.data.BufferSize
import tv.receivarr.app.core.data.DeviceSettings
import tv.receivarr.app.core.data.DispatcharrVersion
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.ui.accentColor
import tv.receivarr.app.core.ui.accentLabel
import tv.receivarr.app.core.ui.agentLabel
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.OutlinedTextField
import tv.receivarr.app.core.net.Agent
import tv.receivarr.app.core.net.AgentKind
import androidx.compose.material.icons.outlined.NewReleases
import tv.receivarr.app.core.ui.appColors
import tv.receivarr.app.core.ui.bufferLabel
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.mobile.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import tv.receivarr.core.R as CoreR
import tv.receivarr.mobile.R
import tv.receivarr.app.core.screen.LocalSettingsDraft
import tv.receivarr.app.core.screen.SettingsDraft
import androidx.compose.runtime.CompositionLocalProvider

/** The TV's settings, in the same groups. */
@Composable
fun SettingsScreen(container: CoreContainer, onBack: () -> Unit) {
    // Choices wait here for Save; going back leaves them.
    val draft = remember { SettingsDraft() }
    CompositionLocalProvider(LocalSettingsDraft provides draft) {
        Page(stringResource(CoreR.string.nav_settings), navigation = { BackButton(onBack) }) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    if (container.session.servers?.simple == true) MyList(container) else Servers(container)
                    Appearance(container)
                    ChannelsAndGuide(container)
                    PlayerSettings(container)
                    Parental(container)
                    Learning(container)
                    About(container)
                }
                SaveBar(
                    draft.dirty, draft::discard, { container.scope.launch { container.save(draft) } },
                    around = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier, tint: Color = Theme.colors.text, background: Color = Color.Transparent) =
    RoundButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreR.string.back), onBack, modifier, tint = tint, background = background)

@Composable
fun Section(title: Int, content: @Composable () -> Unit) {
    SectionTitle(stringResource(title))
    Group(content)
}

/** Simple mode has no account page: the list in use and what its provider says about it sit here. */
@Composable
private fun MyList(container: CoreContainer) {
    val scope = rememberCoroutineScope()
    val account by container.session.account.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    val host = runCatching { URI(container.session.servers?.dispatcharr.orEmpty()).host }.getOrNull().orEmpty()
    Section(CoreR.string.list_title) {
        SettingRow(container.session.credentials?.username.orEmpty(), host) {
            ActionButton(stringResource(CoreR.string.account_refresh), { scope.launch { container.session.refreshAccount() } }, Icons.Outlined.Refresh)
        }
        account?.takeIf { it.maxConnections > 0 }?.let {
            HorizontalDivider()
            SettingRow(stringResource(CoreR.string.list_streams), "${it.activeConnections} / ${it.maxConnections}") {}
        }
        account?.expires?.let {
            HorizontalDivider()
            SettingRow(stringResource(CoreR.string.list_expires), DateFormat.getDateInstance(DateFormat.LONG).format(Date(it))) {}
        }
        HorizontalDivider()
        SettingRow(stringResource(CoreR.string.list_remove), stringResource(CoreR.string.list_remove_message)) {
            DangerButton(stringResource(CoreR.string.list_remove), { confirm = true }, Icons.Outlined.DeleteOutline)
        }
        HorizontalDivider()
        TailscaleInfo()
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(CoreR.string.list_remove_title)) },
            text = { Text(stringResource(CoreR.string.list_remove_message)) },
            confirmButton = { DangerButton(stringResource(CoreR.string.list_remove), { confirm = false; container.session.signOut() }, Icons.Outlined.DeleteOutline) },
            dismissButton = { CancelButton(stringResource(CoreR.string.cancel), { confirm = false }, Icons.Filled.Close) },
        )
    }
}

/** What the app is connected to. Nothing is changed here: to change it, the connection is removed. */
@Composable
private fun Servers(container: CoreContainer) {
    val servers by container.settings.servers.collectAsStateWithLifecycle(container.session.servers)
    var confirm by remember { mutableStateOf(false) }
    Section(CoreR.string.settings_servers) {
        SettingRow(stringResource(CoreR.string.settings_dispatcharr_title), servers?.dispatcharr.orEmpty())
        HorizontalDivider()
        val off = stringResource(CoreR.string.off)
        val companion = servers?.companion?.let { if (servers?.useCompanion == true) it else "$it · $off" }
        SettingRow(stringResource(CoreR.string.settings_companion_title), companion ?: stringResource(CoreR.string.settings_companion_none))
        HorizontalDivider()
        TailscaleInfo()
        HorizontalDivider()
        ConnectionTest(container)
        HorizontalDivider()
        SettingRow(stringResource(CoreR.string.connection_remove), stringResource(CoreR.string.connection_remove_desc)) {
            DangerButton(stringResource(CoreR.string.connection_remove_action), { confirm = true }, Icons.Outlined.DeleteOutline)
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(CoreR.string.connection_remove)) },
            text = { Text(stringResource(CoreR.string.connection_remove_desc)) },
            confirmButton = { DangerButton(stringResource(CoreR.string.connection_remove_action), { confirm = false; container.session.removeConnection() }, Icons.Outlined.DeleteOutline) },
            dismissButton = { CancelButton(stringResource(CoreR.string.cancel), { confirm = false }, Icons.Filled.Close) },
        )
    }
}

/** Asks each server in use whether it answers, by the way the app reaches it now (Tailscale or not). */
@Composable
private fun ConnectionTest(container: CoreContainer) {
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    val context = LocalContext.current
    SettingRow(stringResource(CoreR.string.connection_title), result) {
        ActionButton(stringResource(CoreR.string.connection_test), {
            val servers = container.session.servers ?: return@ActionButton
            testing = true
            result = ""
            scope.launch {
                result = sayConnection(context, container, servers)
                testing = false
            }
        }, Icons.Outlined.NetworkCheck, loading = testing)
    }
}

@Composable
private fun Appearance(container: CoreContainer) {
    val draft = LocalSettingsDraft.current
    val savedLook by container.settings.look.collectAsStateWithLifecycle(Look())
    val look = draft.shown("look", savedLook)
    val context = LocalContext.current
    val savedLanguage = remember { DeviceSettings.languageChoice(context) }
    val language = draft.shown(SettingsDraft.LANGUAGE, savedLanguage)
    val savedStretch by container.settings.stretchPictures.collectAsStateWithLifecycle(true)
    val stretch = draft.shown("stretch", savedStretch)
    fun set(l: Look) = draft.pick("look", savedLook, l) { container.settings.saveLook(it) }
    val device = isSystemInDarkTheme()
    Section(CoreR.string.settings_look) {
        SettingRow(stringResource(CoreR.string.settings_theme), stringResource(CoreR.string.settings_theme_desc)) {
            Picker(
                look.dark.takeUnless { look.system }, listOf(null, true, false),
                { stringResource(when (it) { null -> CoreR.string.settings_system; true -> CoreR.string.settings_dark; else -> CoreR.string.settings_light }) },
                { set(if (it == null) look.copy(system = true) else look.copy(dark = it, system = false)) }, dot = { appColors(Look(dark = it ?: device)).bg },
            )
        }
        HorizontalDivider()
        SettingRow(stringResource(CoreR.string.settings_accent), stringResource(CoreR.string.settings_accent_desc)) {
            Picker(look.accent, Accent.entries, { stringResource(accentLabel(it)) }, { set(look.copy(accent = it)) }, dot = { accentColor(it, if (look.system) device else look.dark) })
        }
        HorizontalDivider()
        SettingRow(stringResource(CoreR.string.settings_language_title), stringResource(CoreR.string.settings_language_desc)) {
            val automatic = stringResource(CoreR.string.settings_language_auto)
            Picker(
                language, listOf("") + DeviceSettings.LANGUAGES,
                { if (it == "") automatic else if (it == "pt") "Português" else "English" },
                { picked -> draft.pick(SettingsDraft.LANGUAGE, savedLanguage, picked) { container.settings.setLanguageChoice(it) } },
            )
        }
        HorizontalDivider()
        SwitchRow(
            stringResource(CoreR.string.settings_stretch_title), stringResource(CoreR.string.settings_stretch_desc),
            stretch, { on -> draft.pick("stretch", savedStretch, on) { container.settings.saveStretchPictures(it) } },
        )
    }
}

@Composable
private fun ChannelsAndGuide(container: CoreContainer) {
    val config by container.session.config.collectAsStateWithLifecycle()
    val draft = LocalSettingsDraft.current
    val savedHours by container.settings.refreshHours.collectAsStateWithLifecycle(0)
    val hours = draft.shown("refresh", savedHours)
    val tv by container.tv.data.collectAsStateWithLifecycle()
    Section(CoreR.string.settings_data) {
        // With Dispatcharr the schedule that counts is set there.
        if (container.session.servers?.simple == true) {
            SettingRow(stringResource(CoreR.string.settings_refresh_title), stringResource(CoreR.string.settings_refresh_desc)) {
                Picker(
                    hours, listOf(0, 1, 2, 6, 12, 24),
                    { if (it == 0) stringResource(CoreR.string.settings_refresh_auto, config.epgTtlHours) else stringResource(CoreR.string.settings_refresh_hours, it) },
                    { picked -> draft.pick("refresh", savedHours, picked) { container.settings.saveRefreshHours(it) } },
                )
            }
            HorizontalDivider()
        }
        SettingRow(
            stringResource(CoreR.string.settings_guide_title),
            if (tv.guideLoadedAt == 0L) stringResource(CoreR.string.settings_updated_never)
            else stringResource(CoreR.string.settings_updated_at, SimpleDateFormat("dd/MM HH:mm", Locale.ROOT).format(Date(tv.guideLoadedAt))),
        ) {
            GuideRefreshButton(container)
        }
    }
}

@Composable
private fun PlayerSettings(container: CoreContainer) {
    val settings = container.settings
    val draft = LocalSettingsDraft.current
    val savedStep by settings.rewindStepSec.collectAsStateWithLifecycle(DEFAULT_STEP_S)
    val step = draft.shown("rewind", savedStep)
    val savedLocalRewind by container.localRewind.collectAsStateWithLifecycle()
    val localRewind = draft.shown("localRewind", savedLocalRewind)
    val savedBuffer by container.bufferSize.collectAsStateWithLifecycle()
    val buffer = draft.shown("buffer", savedBuffer)
    val savedDecoder by container.videoDecoder.collectAsStateWithLifecycle()
    val decoder = draft.shown("decoder", savedDecoder)
    val savedSleep by settings.sleepMinutes.collectAsStateWithLifecycle(0)
    val sleep = draft.shown("sleep", savedSleep)
    Section(CoreR.string.settings_player) {
        SettingRow(stringResource(CoreR.string.settings_rewind_title), stringResource(CoreR.string.settings_rewind_desc)) {
            Picker(
                step, listOf(5, 10, 30, 60, 300),
                { if (it < 60) stringResource(CoreR.string.unit_seconds, it) else stringResource(CoreR.string.unit_minutes, it / 60) },
                { picked -> draft.pick("rewind", savedStep, picked) { settings.saveRewindStep(it) } },
            )
        }
        HorizontalDivider()
        SettingRow(stringResource(CoreR.string.local_rewind), stringResource(CoreR.string.local_rewind_note)) {
            Picker(
                localRewind, listOf(0, 60, 120, 300),
                { if (it == 0) stringResource(CoreR.string.local_rewind_off) else stringResource(CoreR.string.unit_minutes, it / 60) },
                { picked -> draft.pick("localRewind", savedLocalRewind, picked) { settings.saveLocalRewind(it) } },
            )
        }
        HorizontalDivider()
        SettingRow(stringResource(CoreR.string.settings_buffer_title), stringResource(CoreR.string.settings_buffer_desc)) {
            Picker(buffer, BufferSize.entries, { stringResource(bufferLabel(it)) }, { picked -> draft.pick("buffer", savedBuffer, picked) { settings.saveBufferSize(it) } })
        }
        HorizontalDivider()
        SettingRow(stringResource(CoreR.string.settings_decoder_title), stringResource(CoreR.string.settings_decoder_desc)) {
            Picker(decoder, VideoDecoder.entries, { stringResource(decoderLabel(it)) }, { picked -> draft.pick("decoder", savedDecoder, picked) { settings.saveVideoDecoder(it) } })
        }
        HorizontalDivider()
        SettingRow(stringResource(CoreR.string.settings_sleep_title), stringResource(CoreR.string.settings_sleep_desc)) {
            Picker(
                sleep, listOf(0, 30, 60, 90, 120, 180, 240),
                { if (it == 0) stringResource(CoreR.string.off) else stringResource(CoreR.string.unit_minutes, it) },
                { picked -> draft.pick("sleep", savedSleep, picked) { settings.saveSleepMinutes(it) } },
            )
        }
        HorizontalDivider()
        val savedAgent by settings.agent.collectAsStateWithLifecycle(Agent())
        val agent = draft.shown("agent", savedAgent)
        fun set(a: Agent) = draft.pick("agent", savedAgent, a) { settings.saveAgent(it) }
        SettingRow(stringResource(CoreR.string.settings_agent_title), stringResource(CoreR.string.settings_agent_desc)) {
            Picker(agent.kind, AgentKind.entries, { stringResource(agentLabel(it)) }, { set(agent.copy(kind = it)) })
        }
        if (agent.kind == AgentKind.CUSTOM) OutlinedTextField(
            agent.custom, { set(agent.copy(custom = it)) }, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            singleLine = true, placeholder = { Text(Agent().header(container.updates.version), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
    }
}

private enum class PinStep { NEW, REPEAT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Parental(container: CoreContainer) {
    val parental = container.parental
    var step by remember { mutableStateOf<PinStep?>(null) }
    var first by remember { mutableStateOf("") }
    var choosing by remember { mutableStateOf(false) }
    val pinHash by parental.pinHash.collectAsStateWithLifecycle()
    val locked by parental.locked.collectAsStateWithLifecycle()
    val allUnlocked by parental.allUnlocked.collectAsStateWithLifecycle()
    Section(CoreR.string.settings_parental) {
        SettingRow(
            stringResource(CoreR.string.settings_pin_title),
            stringResource(if (pinHash == null) CoreR.string.settings_pin_none else CoreR.string.settings_pin_desc),
        ) {
            if (pinHash == null) ActionButton(stringResource(CoreR.string.pin_set), { step = PinStep.NEW }, Icons.Outlined.Lock)
        }
        if (pinHash != null) {
            Row(Modifier.padding(start = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(stringResource(CoreR.string.pin_change), { parental.ask { step = PinStep.NEW } }, Icons.Outlined.Password)
                ActionButton(stringResource(CoreR.string.pin_remove), { parental.ask { parental.setPin(null); container.toasts.info(CoreR.string.pin_removed) } }, Icons.Outlined.LockOpen)
            }
            HorizontalDivider()
            SettingRow(stringResource(CoreR.string.settings_locked_title), pluralStringResource(CoreR.plurals.settings_locked_desc, locked.size, locked.size)) {
                ActionButton(stringResource(CoreR.string.locked_pick), { parental.ask { choosing = true } }, Icons.Outlined.Checklist)
            }
            HorizontalDivider()
            SettingRow(
                stringResource(CoreR.string.settings_unlock_title),
                stringResource(if (allUnlocked) CoreR.string.settings_unlock_on else CoreR.string.settings_unlock_desc),
            ) {
                if (allUnlocked) ActionButton(stringResource(CoreR.string.lock_again), { parental.relock() }, Icons.Outlined.Lock)
                else ActionButton(stringResource(CoreR.string.unlock_all), { parental.ask { parental.unlockAll() } }, Icons.Outlined.LockOpen)
            }
        }
    }
    step?.let { s ->
        val mismatch = stringResource(CoreR.string.pin_mismatch)
        PinDialog(
            title = stringResource(if (s == PinStep.NEW) CoreR.string.pin_new else CoreR.string.pin_repeat),
            subtitle = null,
            onPin = { pin ->
                when {
                    s == PinStep.NEW -> { first = pin; step = PinStep.REPEAT; null }
                    pin == first -> { parental.setPin(pin); container.toasts.info(CoreR.string.pin_saved); step = null; null }
                    else -> { step = PinStep.NEW; mismatch }
                }
            },
            onDismiss = { step = null },
        )
    }
    if (choosing) ModalBottomSheet({ choosing = false }) {
        val tv by container.tv.data.collectAsStateWithLifecycle()
        Text(stringResource(CoreR.string.settings_locked_title), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleLarge)
        LazyColumn {
            items(tv.channels, key = { it.id }) { ch ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${ch.num}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Logo(ch, Modifier.size(64.dp, 36.dp))
                    Text(ch.name, Modifier.weight(1f), maxLines = 1)
                    Switch(ch.id in locked, { on -> parental.setLocked(ch.id, on) })
                }
            }
        }
    }
}

@Composable
private fun Learning(container: CoreContainer) {
    var confirm by remember { mutableStateOf(false) }
    var tidying by remember { mutableStateOf(false) }
    val unused by container.unusedCategories.collectAsStateWithLifecycle(emptyList())
    Section(CoreR.string.settings_learning) {
        SettingRow(stringResource(CoreR.string.settings_clear_title), stringResource(clearHint(container.session.companion != null))) {
            DangerButton(stringResource(CoreR.string.settings_clear), { confirm = true }, Icons.Outlined.DeleteSweep)
        }
        HorizontalDivider()
        SettingRow(
            stringResource(CoreR.string.unused_cats_title),
            if (unused.isEmpty()) stringResource(CoreR.string.unused_cats_none) else stringResource(CoreR.string.unused_cats_some, unused.size),
        ) {
            DangerButton(stringResource(CoreR.string.unused_cats_clear), { tidying = true }, Icons.Outlined.DeleteSweep, enabled = unused.isNotEmpty())
        }
    }
    if (tidying) Confirm(
        stringResource(CoreR.string.unused_cats_ask), stringResource(CoreR.string.unused_cats_message, unused.joinToString()), stringResource(CoreR.string.unused_cats_clear),
        danger = true, icon = Icons.Outlined.DeleteSweep,
        onConfirm = { container.clearCategories(unused); tidying = false }, onDismiss = { tidying = false },
    )
    if (confirm) Confirm(
        stringResource(CoreR.string.settings_clear), stringResource(clearHint(container.session.companion != null)), stringResource(CoreR.string.settings_clear),
        danger = true, icon = Icons.Outlined.DeleteSweep,
        onConfirm = { container.clearHistory(); confirm = false }, onDismiss = { confirm = false },
    )
}

/** There only after a crash: the report, to copy or send on. */
@Composable
private fun CrashRow(container: CoreContainer) {
    val context = LocalContext.current
    val report = remember { CrashReports.read(context.filesDir) } ?: return
    HorizontalDivider()
    SettingRow(stringResource(CoreR.string.crash_title), stringResource(CoreR.string.crash_desc)) {
        ActionButton(stringResource(CoreR.string.crash_copy), {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Receivarr crash", report))
            container.toasts.info(CoreR.string.crash_copied)
        }, Icons.Outlined.ContentCopy)
    }
}

@Composable
private fun About(container: CoreContainer) {
    val config by container.session.config.collectAsStateWithLifecycle()
    val running by produceState<String?>(null) { value = container.session.source.version() }
    Section(CoreR.string.nav_about) {
        val checking by container.updates.checking.collectAsStateWithLifecycle()
        SettingRow(stringResource(CoreR.string.settings_version, container.updates.version), stringResource(CoreR.string.settings_update_desc)) {
            ActionButton(stringResource(CoreR.string.update_check), { container.updates.checkNow() }, Icons.Outlined.SystemUpdate, loading = checking)
        }
        HorizontalDivider()
        SettingRow(stringResource(CoreR.string.whats_new), stringResource(CoreR.string.whats_new_desc)) {
            ActionButton(stringResource(CoreR.string.whats_new_show), container.whatsNew::show, Icons.Outlined.NewReleases)
        }
        HorizontalDivider()
        SettingRow(
            stringResource(R.string.app_name),
            "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.GIT_COMMIT} · " +
                stringResource(CoreR.string.about_built, SimpleDateFormat("yyyy-MM-dd ", Locale.ROOT).format(Date(BuildConfig.BUILD_TIME)) + hhmm(BuildConfig.BUILD_TIME)) +
                if (BuildConfig.DEBUG) " · debug" else "",
        )
        CrashRow(container)
        // Simple mode has no Dispatcharr to speak of.
        if (container.session.servers?.simple != true) {
            HorizontalDivider()
            SettingRow("Dispatcharr", stringResource(CoreR.string.about_running) + ": " + (running?.let { "v$it" } ?: "—") + "\n" + stringResource(CoreR.string.about_supported) + ": v${DispatcharrVersion.supported}")
        }
    }
    Text(
        stringResource(CoreR.string.disclaimer), Modifier.padding(16.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
