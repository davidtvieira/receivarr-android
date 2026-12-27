package tv.receivarr.app.ui.settings

import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Group
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.components.ChannelLogo
import tv.receivarr.app.ui.components.Dropdown
import tv.receivarr.app.ui.components.SidePanel
import tv.receivarr.app.ui.components.TvSwitch
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** Which channels need the parental PIN: every channel (or one group's) with a lock switch. */
@Composable
fun LockedChannelsPanel(onDismiss: () -> Unit) {
    val container = appContainer
    val c = Theme.colors
    val tv by container.tv.data.collectAsState()
    val locked by container.parental.locked.collectAsState()
    var group by remember { mutableStateOf<Group?>(null) }
    val shown = remember(tv.channels, group) { tv.channels.filter { group == null || it.groupId == group?.id } }
    val groups = remember(tv.channels, tv.groups) {
        val used = tv.channels.mapTo(HashSet()) { it.groupId }
        listOf<Group?>(null) + tv.groups.filter { it.id in used }
    }

    SidePanel(onDismiss, width = 900, scroll = false) {
        Column(Modifier.padding(56.px), verticalArrangement = Arrangement.spacedBy(24.px)) {
            Text(stringResource(CoreR.string.settings_locked_title), style = Theme.type.h2, color = c.text)
            Text(pluralStringResource(CoreR.plurals.settings_locked_desc, locked.size, locked.size), style = Theme.type.body, color = c.textDim)
            Dropdown(
                value = group,
                options = groups,
                label = { g -> g?.name ?: stringResource(CoreR.string.all_channels) },
                onSelect = { group = it },
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.px)) {
                items(shown, key = { it.id }) { ch ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.px),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.px),
                    ) {
                        Text("${ch.num}", style = Theme.type.body, color = c.muted, modifier = Modifier.width(64.px))
                        ChannelLogo(ch, Modifier.size(96.px, 54.px), initialsStyle = Theme.type.body, nameFallback = true)
                        Spacer(Modifier.weight(1f))
                        TvSwitch(ch.id in locked, { on -> container.parental.setLocked(ch.id, on) })
                    }
                }
            }
        }
    }
}
