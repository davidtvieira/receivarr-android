package tv.receivarr.app.ui.settings

import androidx.compose.foundation.isSystemInDarkTheme
import tv.receivarr.app.core.ui.accentLabel
import tv.receivarr.app.core.ui.accentColor
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.data.Accent
import tv.receivarr.app.core.data.DeviceSettings
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.screen.LocalSettingsDraft
import tv.receivarr.app.core.screen.SettingsDraft

/** Theme, accent colour, language, pictures, Home's live preview and animations. */
@Composable
internal fun LookSection() {
    val container = appContainer
    val draft = LocalSettingsDraft.current
    val savedLook by container.settings.look.collectAsState(Look())
    val savedAnimations by container.settings.animations.collectAsState(true)
    val savedStretch by container.settings.stretchPictures.collectAsState(true)
    val savedPreview by container.settings.livePreview.collectAsState(true)
    val livePreview = draft.shown("live_preview", savedPreview)
    val look = draft.shown("look", savedLook)
    val animations = draft.shown("animations", savedAnimations)
    val stretch = draft.shown("stretch", savedStretch)
    val device = isSystemInDarkTheme()
    fun setLook(l: Look) = draft.pick("look", savedLook, l) { container.settings.saveLook(it) }
    // Language: on saving, the screen is rebuilt in the new language, back on Settings.
    val context = LocalContext.current
    val savedLanguage = remember { DeviceSettings.languageChoice(context) }
    val language = draft.shown(SettingsDraft.LANGUAGE, savedLanguage)

    SettingsSection(stringResource(CoreR.string.settings_look)) {
        ChoiceSetting(
            stringResource(CoreR.string.settings_theme), stringResource(CoreR.string.settings_theme_desc),
            value = look.dark.takeUnless { look.system }, options = listOf(null, true, false),
            label = { dark -> stringResource(when (dark) { null -> CoreR.string.settings_system; true -> CoreR.string.settings_dark; else -> CoreR.string.settings_light }) },
            onSelect = { dark -> setLook(if (dark == null) look.copy(system = true) else look.copy(dark = dark, system = false)) },
            // The theme's background: near-black or near-white.
            dot = { dark -> if (dark ?: device) Color(0xFF18181B) else Color(0xFFFAFAFA) },
        )
        SettingDivider()
        ChoiceSetting(
            stringResource(CoreR.string.settings_accent), stringResource(CoreR.string.settings_accent_desc),
            value = look.accent, options = Accent.entries.toList(),
            label = { stringResource(accentLabel(it)) },
            onSelect = { setLook(look.copy(accent = it)) },
            dot = { accentColor(it, if (look.system) device else look.dark) },
        )
        SettingDivider()
        ChoiceSetting(
            stringResource(CoreR.string.settings_language_title), stringResource(CoreR.string.settings_language_desc),
            value = language, options = listOf("") + DeviceSettings.LANGUAGES,
            label = {
                when (it) {
                    "" -> stringResource(CoreR.string.settings_language_auto)
                    "pt" -> "Português"
                    else -> "English"
                }
            },
            onSelect = { picked ->
                draft.pick(SettingsDraft.LANGUAGE, savedLanguage, picked) {
                    container.settings.setLanguageChoice(it)
                }
            },
        )
        SettingDivider()
        OnOffSetting(
            stringResource(CoreR.string.settings_stretch_title), stringResource(CoreR.string.settings_stretch_desc),
            stretch, { on -> draft.pick("stretch", savedStretch, on) { container.settings.saveStretchPictures(it) } },
        )
        SettingDivider()
        OnOffSetting(
            stringResource(CoreR.string.settings_live_preview_title), stringResource(CoreR.string.settings_live_preview_desc),
            livePreview, { on -> draft.pick("live_preview", savedPreview, on) { container.settings.saveLivePreview(it) } },
        )
        SettingDivider()
        OnOffSetting(
            stringResource(CoreR.string.settings_animations_title), stringResource(CoreR.string.settings_animations_desc),
            animations, { on -> draft.pick("animations", savedAnimations, on) { container.settings.saveAnimations(it) } },
        )
    }
}
