package tv.receivarr.app.ui.settings

import tv.receivarr.app.core.data.DEFAULT_STEP_S
import tv.receivarr.app.core.ui.decoderLabel
import tv.receivarr.app.core.data.VideoDecoder
import tv.receivarr.app.core.ui.bufferLabel
import tv.receivarr.core.R as CoreR
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import tv.receivarr.app.core.net.Agent
import tv.receivarr.app.core.net.AgentKind
import tv.receivarr.app.core.ui.agentLabel
import tv.receivarr.app.ui.components.TvTextField
import tv.receivarr.app.ui.theme.px
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.data.BufferSize
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.screen.LocalSettingsDraft

/** Rewind step, auto frame rate, buffer, sleep timer and picture-in-picture. */
@Composable
internal fun PlayerSection() {
    val container = appContainer
    val draft = LocalSettingsDraft.current
    val settings = container.settings
    val savedStep by settings.rewindStepSec.collectAsState(DEFAULT_STEP_S)
    val step = draft.shown("rewind", savedStep)
    val savedLocalRewind by container.localRewind.collectAsState()
    val localRewind = draft.shown("localRewind", savedLocalRewind)
    val savedAutoFps by settings.autoFrameRate.collectAsState(false)
    val autoFps = draft.shown("autoFps", savedAutoFps)
    val savedBuffer by container.bufferSize.collectAsState()
    val buffer = draft.shown("buffer", savedBuffer)
    val savedDecoder by container.videoDecoder.collectAsState()
    val decoder = draft.shown("decoder", savedDecoder)
    val savedSleep by settings.sleepMinutes.collectAsState(0)
    val sleep = draft.shown("sleep", savedSleep)
    val savedPip by container.pipEnabled.collectAsState()
    val pip = draft.shown("pip", savedPip)
    val canPip = container.pipSupported

    SettingsSection(stringResource(CoreR.string.settings_player)) {
        ChoiceSetting(
            stringResource(CoreR.string.settings_rewind_title), stringResource(CoreR.string.settings_rewind_desc),
            value = step, options = listOf(5, 10, 30, 60, 300),
            label = { s -> if (s < 60) stringResource(CoreR.string.unit_seconds, s) else stringResource(CoreR.string.unit_minutes, s / 60) },
            onSelect = { s -> draft.pick("rewind", savedStep, s) { settings.saveRewindStep(it) } },
        )
        SettingDivider()
        ChoiceSetting(
            stringResource(CoreR.string.local_rewind), stringResource(CoreR.string.local_rewind_note),
            value = localRewind, options = listOf(0, 60, 120, 300),
            label = { s -> if (s == 0) stringResource(CoreR.string.local_rewind_off) else stringResource(CoreR.string.unit_minutes, s / 60) },
            onSelect = { s -> draft.pick("localRewind", savedLocalRewind, s) { settings.saveLocalRewind(it) } },
        )
        SettingDivider()
        OnOffSetting(
            stringResource(CoreR.string.settings_auto_fps_title), stringResource(CoreR.string.settings_auto_fps_desc),
            autoFps, { on -> draft.pick("autoFps", savedAutoFps, on) { settings.saveAutoFrameRate(it) } },
        )
        SettingDivider()
        ChoiceSetting(
            stringResource(CoreR.string.settings_buffer_title), stringResource(CoreR.string.settings_buffer_desc),
            value = buffer, options = BufferSize.entries.toList(),
            label = { stringResource(bufferLabel(it)) },
            onSelect = { b -> draft.pick("buffer", savedBuffer, b) { settings.saveBufferSize(it) } },
        )
        SettingDivider()
        ChoiceSetting(
            stringResource(CoreR.string.settings_decoder_title), stringResource(CoreR.string.settings_decoder_desc),
            value = decoder, options = VideoDecoder.entries.toList(),
            label = { stringResource(decoderLabel(it)) },
            onSelect = { d -> draft.pick("decoder", savedDecoder, d) { settings.saveVideoDecoder(it) } },
        )
        SettingDivider()
        ChoiceSetting(
            stringResource(CoreR.string.settings_sleep_title), stringResource(CoreR.string.settings_sleep_desc),
            value = sleep, options = listOf(0, 30, 60, 90, 120, 180, 240),
            label = { m -> if (m == 0) stringResource(CoreR.string.off) else stringResource(CoreR.string.unit_minutes, m) },
            onSelect = { m -> draft.pick("sleep", savedSleep, m) { settings.saveSleepMinutes(it) } },
        )
        SettingDivider()
        // Always listed; on a TV without picture-in-picture it's off and says so.
        OnOffSetting(
            stringResource(CoreR.string.settings_pip_title),
            stringResource(if (canPip) CoreR.string.settings_pip_desc else CoreR.string.settings_pip_unsupported),
            pip && canPip, { on -> draft.pick("pip", savedPip, on) { settings.savePip(it) } },
            enabled = canPip,
        )
        SettingDivider()
        val savedAgent by settings.agent.collectAsState(Agent())
        val agent = draft.shown("agent", savedAgent)
        fun set(a: Agent) = draft.pick("agent", savedAgent, a) { settings.saveAgent(it) }
        ChoiceSetting(
            stringResource(CoreR.string.settings_agent_title), stringResource(CoreR.string.settings_agent_desc),
            value = agent.kind, options = AgentKind.entries.toList(),
            label = { stringResource(agentLabel(it)) }, onSelect = { set(agent.copy(kind = it)) },
        )
        if (agent.kind == AgentKind.CUSTOM) TvTextField(
            value = agent.custom, onValueChange = { set(agent.copy(custom = it)) }, label = "",
            placeholder = Agent().header(container.updates.version), imeAction = ImeAction.Done,
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.px),
        )
    }
}
