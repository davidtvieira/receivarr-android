package tv.receivarr.app.ui.settings

import tv.receivarr.app.ui.components.TvSwitch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.Text
import tv.receivarr.app.ui.components.Dropdown
import tv.receivarr.app.ui.dialogs.SectionTitle
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** A group of settings under a small upper-case title, on one rounded card. */
@Composable
internal fun SettingsSection(title: String, content: @Composable () -> Unit) {
    SectionTitle(title, Modifier.padding(top = 16.px, start = 8.px))
    Column(
        Modifier.fillMaxWidth().clip(Radii.card).background(Theme.colors.surface).padding(horizontal = 32.px, vertical = 8.px),
    ) { content() }
}

/** One setting: its name with a short description under it on the left, its control on the right. */
@Composable
internal fun Setting(title: String, description: String, details: (@Composable () -> Unit)? = null, control: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 20.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(40.px),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.px)) {
            Text(title, style = Theme.type.cardTitle, color = Theme.colors.text)
            if (description.isNotEmpty()) Text(description, style = Theme.type.body, color = Theme.colors.muted)
            details?.invoke()
        }
        control()
    }
}

@Composable
internal fun SettingDivider() = Box(Modifier.fillMaxWidth().height(2.px).background(Theme.colors.border))

/** A setting picked from a list. */
@Composable
internal fun <T> ChoiceSetting(
    title: String,
    description: String,
    value: T,
    options: List<T>,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    dot: ((T) -> Color)? = null,
    enabled: Boolean = true,
) = Setting(title, description) {
    Dropdown(value = value, options = options, label = label, onSelect = onSelect, dot = dot, enabled = enabled)
}

/** A setting that is on or off. */
@Composable
internal fun OnOffSetting(title: String, description: String, on: Boolean, onSelect: (Boolean) -> Unit, enabled: Boolean = true) =
    Setting(title, description) { TvSwitch(on, onSelect, enabled = enabled) }
