package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.RoundButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.layout.layout
import tv.receivarr.app.core.screen.found
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.data.ChannelFilter
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.screen.GuideViewModel
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.core.R as CoreR

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val TICK = 30 * MINUTE
private val MINUTE_WIDTH = 4.dp
private val CHANNEL_WIDTH = 108.dp
private val ROW_HEIGHT = 64.dp

private fun width(ms: Long): Dp = MINUTE_WIDTH * (ms.toFloat() / MINUTE)

/** The TV's guide: a timeline from 12 h back to 24 h ahead, dragged in both directions. */
@Composable
fun GuideScreen(container: CoreContainer, onPlay: (Channel, List<Channel>) -> Unit) {
    val vm = viewModel(key = "guide-${container.session.setupCount}") { GuideViewModel(container.tv, container.user, container.browse) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val loading by container.tv.loading.collectAsStateWithLifecycle()
    val config by container.session.config.collectAsStateWithLifecycle()
    val now = rememberNow()
    var picked by remember { mutableStateOf<Airing?>(null) }
    // The timeline is fixed when the page opens.
    val start = remember { System.currentTimeMillis() }
    val from = remember { (start - 12 * HOUR) / TICK * TICK }
    val to = start + 24 * HOUR
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    fun pixels(ms: Long) = with(density) { width(ms).roundToPx() }
    val nowPosition = pixels(System.currentTimeMillis() - from - 30 * MINUTE)
    // Opens a little before now.
    val across = rememberScrollState(nowPosition)
    // Only the programmes around what is on screen are built: a whole day of every row at once
    // froze the page as it opened. It moves in half-hour steps, not with every pixel dragged.
    val screen = (LocalConfiguration.current.screenWidthDp / MINUTE_WIDTH.value).toLong() * MINUTE
    val shown = remember(screen) {
        derivedStateOf {
            val left = from + (across.value / pixels(HOUR).toFloat() * HOUR).toLong()
            val step = left / TICK * TICK
            (step - HOUR)..(step + screen + HOUR)
        }
    }

    // Every match still to end; a new search starts at the first.
    val results = remember(ui.matches, ui.channels) { ui.found(System.currentTimeMillis()) }
    val rows = rememberLazyListState()
    var at by remember { mutableIntStateOf(0) }
    suspend fun show(i: Int) {
        val (row, _, begins) = results.getOrNull(i) ?: return
        at = i
        rows.animateScrollToItem(row)
        across.animateScrollTo((pixels(maxOf(begins, from) - from) - pixels(30 * MINUTE)).coerceAtLeast(0))
    }
    LaunchedEffect(ui.query, results.firstOrNull()?.key) { at = 0; show(0) }

    Page(stringResource(CoreR.string.nav_guide), actions = {
        RoundButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(CoreR.string.guide_earlier), { scope.launch { across.animateScrollTo(across.value - pixels(3 * HOUR)) } })
        RoundButton(Icons.Outlined.Schedule, stringResource(CoreR.string.guide_now), { scope.launch { across.animateScrollTo(nowPosition) } })
        RoundButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(CoreR.string.guide_later), { scope.launch { across.animateScrollTo(across.value + pixels(3 * HOUR)) } })
    }) {
        // The group's button is as wide as its name (a long one is cut short); search has the rest.
        Row(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchField(query, { vm.query.value = it }, stringResource(CoreR.string.nav_search), Modifier.weight(1f))
            val all = stringResource(CoreR.string.guide_all_groups)
            val favouritesLabel = stringResource(CoreR.string.favourites)
            Box {
                Picker(
                    ui.filter, listOf(ChannelFilter.All, ChannelFilter.Favourites) + ui.groups.map { ChannelFilter.Group(it.id) },
                    { f -> if (f == ChannelFilter.Favourites) favouritesLabel else (f as? ChannelFilter.Group)?.let { g -> ui.groups.firstOrNull { it.id == g.id }?.name } ?: all },
                    { vm.select(it) },
                    modifier = Modifier.widthIn(max = 200.dp),
                )
            }
        }
        if (ui.query.isNotBlank() && results.isNotEmpty()) Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Detail(stringResource(CoreR.string.search_match_of, at.coerceAtMost(results.lastIndex) + 1, results.size), Modifier.weight(1f))
            RoundButton(Icons.Filled.KeyboardArrowUp, stringResource(CoreR.string.search_previous_match), { scope.launch { show((at - 1).mod(results.size)) } })
            RoundButton(Icons.Filled.KeyboardArrowDown, stringResource(CoreR.string.search_next_match), { scope.launch { show((at + 1).mod(results.size)) } })
        }
        when {
            ui.data.isEmpty || (ui.data.guide.isEmpty() && loading) ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Loader() }
            ui.channels.isEmpty() -> Empty(
                if (ui.query.isBlank()) stringResource(CoreR.string.empty_channels) else stringResource(CoreR.string.search_nothing, ui.query),
            )
            else -> {
                TimeHeader(pluralStringResource(CoreR.plurals.guide_count, ui.total, ui.channels.size, ui.total), across, from, to, now)
                LazyColumn(Modifier.fillMaxSize(), state = rows) {
                    items(ui.channels, key = { it.id }) { ch ->
                        GuideRow(
                            ch, ui.data.programmes(ch), from, to, now, across, shown,
                            catchup = config.catchup && ch.hasArchive,
                            favourite = ch.id in ui.favourites, matches = ui.matches, current = results.getOrNull(at)?.key,
                            onChannel = { onPlay(ch, ui.channels) },
                            onFavourite = {
                                container.toggleFavourite(ch.id)
                            },
                            onProgramme = { picked = Airing(ch, it) },
                        )
                        HorizontalDivider(color = Theme.colors.borderSoft)
                    }
                }
            }
        }
    }
    picked?.let { ProgrammeSheet(container, it, onPlay) { picked = null } }
}

/** How many channels are shown, then the half hours, with now marked on them. */
@Composable
private fun TimeHeader(count: String, across: ScrollState, from: Long, to: Long, now: Long) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Detail(count, Modifier.width(CHANNEL_WIDTH).padding(start = 12.dp, end = 4.dp))
        Box(Modifier.weight(1f).horizontalScroll(across), contentAlignment = Alignment.CenterStart) {
            Row {
                var t = from
                while (t < to) {
                    Detail(hhmm(t), Modifier.width(width(TICK)).padding(start = 4.dp))
                    t += TICK
                }
            }
            // Centred on the line that runs down the rows.
            if (now in from..to) Surface(
                Modifier.layout { m, c ->
                    val p = m.measure(c)
                    layout(0, p.height) { p.place((width(now - from) + 1.dp).roundToPx() - p.width / 2, 0) }
                },
                color = Theme.colors.danger, contentColor = Paper, shape = CircleShape,
            ) { Text(hhmm(now), Modifier.padding(horizontal = 6.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall) }
        }
    }
    HorizontalDivider(color = Theme.colors.borderSoft)
}

/** The channel (tap: watch; its marks) and its programmes along the shared timeline. */
@Composable
private fun GuideRow(
    channel: Channel, programmes: List<Programme>, from: Long, to: Long, now: Long, across: ScrollState, shown: State<LongRange>,
    catchup: Boolean, favourite: Boolean, matches: Set<String>, current: String?, onChannel: () -> Unit, onFavourite: () -> Unit, onProgramme: (Programme) -> Unit,
) {
    val c = Theme.colors
    Row(Modifier.fillMaxWidth().height(ROW_HEIGHT)) {
        Row(Modifier.width(CHANNEL_WIDTH).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = onChannel), contentAlignment = Alignment.Center) { Logo(channel, Modifier.size(64.dp, 36.dp)) }
            // Right of the logo, the channel's marks: catch-up, and the star (a tap here changes it).
            Column(
                Modifier.width(36.dp).fillMaxHeight().clickable(onClick = onFavourite),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                if (catchup) Icon(Icons.Outlined.History, stringResource(CoreR.string.account_catchup), Modifier.size(16.dp), tint = c.muted)
                Icon(
                    if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    stringResource(if (favourite) CoreR.string.fav_remove else CoreR.string.fav_add), Modifier.size(18.dp), tint = if (favourite) c.accent else c.muted,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(across)) {
            Box(Modifier.width(width(to - from)).fillMaxHeight()) {
                val near = shown.value
                for (p in programmes) {
                    if (p.end <= maxOf(from, near.first) || p.start >= minOf(to, near.last)) continue
                    // Keyed, so scrolling on keeps the blocks already built.
                    key(p.start) {
                    val live = p.isLive(now)
                    val begin = maxOf(p.start, from)
                    val replayable = p.hasEnded(now) && channel.canReplay(p, now)
                    Column(
                        Modifier.offset(x = width(begin - from)).width(width(minOf(p.end, to) - begin)).fillMaxHeight()
                            .padding(horizontal = 1.dp, vertical = 4.dp).clip(MaterialTheme.shapes.small)
                            .background(if (GuideViewModel.key(channel, p.start) == current) c.accentSoft else if (live) MaterialTheme.colorScheme.secondaryContainer else c.surface)
                            .then(if (GuideViewModel.key(channel, p.start) in matches) Modifier.border(2.dp, c.accent, MaterialTheme.shapes.small) else Modifier)
                            .clickable { onProgramme(p) }.padding(horizontal = 6.dp).inSight(across, begin - from),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        val ink = if (p.hasEnded(now) && !replayable) c.muted else c.text
                        Text(p.title, style = MaterialTheme.typography.bodySmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (replayable) Icon(Icons.Outlined.History, null, Modifier.size(12.dp), tint = ink.copy(alpha = 0.75f))
                            Text("${hhmm(p.start)} – ${hhmm(p.end)}", style = MaterialTheme.typography.labelSmall, color = ink.copy(alpha = 0.75f), maxLines = 1)
                        }
                    }
                    }
                }
                // Where now is.
                if (now in from..to) Box(Modifier.offset(x = width(now - from)).width(2.dp).fillMaxHeight().background(c.danger))
            }
        }
    }
}

/**
 * The text of a block starting [begin] into the timeline stays in sight while its start is off the
 * left edge, down to the last few letters. Read as it is laid out: dragging builds nothing anew.
 */
private fun Modifier.inSight(across: ScrollState, begin: Long) = layout { m, c ->
    val hidden = across.value - width(begin).roundToPx()
    val lead = hidden.coerceIn(0, (c.maxWidth - 48.dp.roundToPx()).coerceAtLeast(0))
    val room = c.maxWidth - lead
    val p = m.measure(c.copy(minWidth = room, maxWidth = room))
    layout(c.maxWidth, p.height) { p.place(lead, 0) }
}
