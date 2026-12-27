package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.Chip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import tv.receivarr.core.R as CoreR
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.util.ticker

const val ALL = ""
const val FAVOURITES = "*"

/** A page's title over its content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    navigation: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, navigationIcon = navigation, actions = actions)
        content()
    }
}

/** The current time, refreshed every half minute. */
@Composable
fun rememberNow(): Long {
    val now by remember { ticker() }.collectAsStateWithLifecycle(System.currentTimeMillis())
    return now
}

/** All, Favourites, then each group that has channels. */
@Composable
fun GroupChips(data: TvData, selected: String, onSelect: (String) -> Unit) {
    val groups = remember(data.channels, data.groups) {
        val used = data.channels.mapTo(HashSet()) { it.groupId }
        data.groups.filter { it.id in used }
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Chip(stringResource(CoreR.string.all_channels), selected == ALL, { onSelect(ALL) }) }
        item { Chip(stringResource(CoreR.string.favourites), selected == FAVOURITES, { onSelect(FAVOURITES) }) }
        items(groups, key = { it.id }) { g -> Chip(g.name, selected == g.id, { onSelect(g.id) }) }
    }
}

/** The channels of the chosen group, in channel order. */
fun TvData.channelsIn(group: String, favourites: Set<String>): List<Channel> = when (group) {
    ALL -> channels
    FAVOURITES -> channels.filter { it.id in favourites }
    else -> channels.filter { it.groupId == group }
}.sortedBy { it.num }

/** A channel's card: its logo, name, what [lines] add under it, and something at the end. */
@Composable
fun ChannelCard(channel: Channel, onClick: () -> Unit, end: @Composable () -> Unit = {}, lines: @Composable ColumnScope.() -> Unit) {
    Card(onClick, Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Logo(channel, Modifier.size(64.dp, 40.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                lines()
            }
            end()
        }
    }
}

/** A grey line under a title. */
@Composable
fun Detail(text: String, modifier: Modifier = Modifier, lines: Int = 1) = Text(
    text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = lines, overflow = TextOverflow.Ellipsis,
)

/** A row in a list: title, a line under it, how far in when [progress] is given. */
@Composable
fun Entry(title: String, detail: String, modifier: Modifier = Modifier, progress: Float? = null, start: (@Composable () -> Unit)? = null, end: (@Composable () -> Unit)? = null) {
    ListItem(
        headlineContent = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        modifier = modifier,
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Detail(detail)
                if (progress != null) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
            }
        },
        leadingContent = start,
        trailingContent = end,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/** An empty page: a faint picture, what is missing and what to do about it. */
@Composable
fun Empty(icon: ImageVector, title: String, hint: String) = Column(
    Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Icon(icon, null, Modifier.size(48.dp), tint = Theme.colors.muted)
    Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Text(hint, style = MaterialTheme.typography.bodyMedium, color = Theme.colors.muted, textAlign = TextAlign.Center)
}

/** Fills the page with a word on why it is empty. */
@Composable
fun Empty(text: String) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Text(text, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

/** "21:00", or with the day ("Tue 21:00") when it isn't today. */
@Composable
fun clock(at: Long): String {
    val context = LocalContext.current
    val time = DateFormat.getTimeFormat(context).format(at)
    return if (DateUtils.isToday(at)) time else "${DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY)} $time"
}
