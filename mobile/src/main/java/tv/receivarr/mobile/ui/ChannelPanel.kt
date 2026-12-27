package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.RoundButton
import tv.receivarr.app.core.ui.Chip
import tv.receivarr.app.core.util.fold
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.player.PanelCategory
import tv.receivarr.app.core.player.channels
import tv.receivarr.app.core.ui.ChannelStill
import tv.receivarr.app.core.ui.firstAhead
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.core.ui.schedule
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.core.R as CoreR

private val LIST = 380.dp
/** The channels with a programme list open beside them: their logos alone. */
private val NARROW = 92.dp
private val SIDE = 12.dp
private val TITLE = 56.dp
private val CARD = 74.dp

/**
 * The channel list over the video: Recent, Favourites or a group (it opens on the current
 * channel's). Tap: tune. Hold: the channel's programmes, beside it, the channels narrowing to their
 * logos as on the TV, with the programme on now level with its channel; a logo then shows that
 * channel's.
 */
@Composable
internal fun ChannelPanel(
    container: CoreContainer, current: String?, start: PanelCategory?, programmesOf: Channel?,
    onProgrammesOf: (Channel?) -> Unit, onTune: (Channel, List<Channel>, PanelCategory) -> Unit,
    onDetails: (Airing) -> Unit, onClose: () -> Unit,
) {
    val data by container.tv.data.collectAsStateWithLifecycle()
    val user by container.user.data.collectAsStateWithLifecycle()
    val config by container.session.config.collectAsStateWithLifecycle()
    val now = rememberNow()
    val favourites = user.profile.favs.toSet()
    var category by remember {
        mutableStateOf(start ?: current?.let(data::channel)?.let { PanelCategory.Group(it.groupId) } ?: PanelCategory.Recent)
    }
    // Typing looks through every channel, by name or by what is on it now; the category is then left aside.
    var query by remember { mutableStateOf("") }
    val needle = query.trim().fold()
    val shown = if (needle.isEmpty()) category.channels(data, user.recents, favourites)
        else data.channels.filter { needle in it.name.fold() || data.onNow(it, now)?.title?.fold()?.contains(needle) == true }
    val groups = remember(data.groups, data.channels) { data.groups.filter { g -> data.channels.any { it.groupId == g.id } } }
    val open = programmesOf != null
    // What the programmes showed last, kept while they close.
    var last by remember { mutableStateOf(programmesOf) }
    if (programmesOf != null && programmesOf != last) last = programmesOf
    val fraction = animateFloatAsState(if (open) 1f else 0f, motion(), label = "collapse")
    // Read while laying out and drawing, so a frame of the animation doesn't recompose the rows.
    val collapse = remember(fraction) { { fraction.value } }
    val whole = Modifier.graphicsLayer { alpha = (1f - collapse() * 2f).coerceAtLeast(0f) }
    val scroll = rememberLazyListState()
    val density = LocalDensity.current
    // The categories lie over the list, so narrowed to logos it reaches the top without the rows moving.
    var header by remember { mutableIntStateOf(0) }
    val headerGone by remember(fraction) { derivedStateOf { fraction.value > 0.5f } }
    // Where the open channel's row is, for its programme on now to start level with it; a row too
    // high for the programmes' title is brought down under it.
    val highest = with(density) { TITLE.roundToPx() }
    var rowTop by remember { mutableIntStateOf(highest) }
    var short by remember { mutableIntStateOf(0) }
    var seen by remember { mutableStateOf<String?>(null) }
    if (programmesOf?.id != seen) {
        seen = programmesOf?.id
        if (seen != null) Snapshot.withoutReadObservation {
            val info = scroll.layoutInfo
            val top = info.visibleItemsInfo.firstOrNull { it.key == seen }?.let { it.offset - info.viewportStartOffset } ?: highest
            rowTop = top.coerceAtLeast(highest)
            short = rowTop - top
        }
    }
    LaunchedEffect(seen) { if (seen != null && short > 0) scroll.animateScrollBy(-short.toFloat()) }

    Surface(Modifier.fillMaxHeight().pointerOpaque(), color = Theme.colors.bg.copy(alpha = 0.95f)) {
        Row {
            Box(
                Modifier.layout { m, c ->
                    val w = (LIST + (NARROW - LIST) * collapse()).roundToPx()
                    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
                    layout(w, p.height) { p.place(0, 0) }
                }.fillMaxHeight().clipToBounds(),
            ) {
                LaunchedEffect(category, needle) { scroll.scrollToItem((shown.indexOfFirst { it.id == current } - 2).coerceAtLeast(0)) }
                val below = with(density) { header.toDp() }
                if (shown.isEmpty()) Box(Modifier.padding(top = below).then(whole)) { Empty(stringResource(CoreR.string.empty_channels)) }
                else LazyColumn(state = scroll, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = below + SIDE, bottom = SIDE), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(shown, key = { it.id }) { ch ->
                        PanelCard(
                            ch, data.onNow(ch, now), now, highlight = if (open) ch.id == programmesOf?.id else ch.id == current,
                            onClick = { if (!open) onTune(ch, if (needle.isEmpty()) shown else data.channels, category) else onProgrammesOf(ch.takeIf { it.id != programmesOf?.id }) },
                            onHold = { onProgrammesOf(ch) }, collapse = collapse,
                            onStill = { Badge("${ch.num}") },
                        ) {
                            if (config.catchup && ch.archiveDays > 0) Icon(Icons.Outlined.History, null, Modifier.size(14.dp), tint = Theme.colors.textDim)
                            if (ch.id in favourites) Icon(Icons.Filled.Star, null, Modifier.size(14.dp), tint = Theme.colors.accent)
                        }
                    }
                }
                if (!headerGone) Column(whole.onSizeChanged { header = it.height }.background(Theme.colors.bg)) {
                    Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(LIST).height(TITLE).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(CoreR.string.player_categories), Modifier.weight(1f).padding(8.dp), style = MaterialTheme.typography.titleMedium)
                        if (!open) RoundButton(Icons.Filled.Close, stringResource(CoreR.string.close), onClose)
                    }
                    SearchField(query, { if (!open) query = it }, stringResource(CoreR.string.panel_search), Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(LIST).padding(start = SIDE, end = SIDE, bottom = 4.dp))
                    if (needle.isEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = SIDE), horizontalArrangement = Arrangement.spacedBy(8.dp), userScrollEnabled = !open) {
                    fun pick(c: PanelCategory) { if (!open) category = c }
                    item { Chip(stringResource(CoreR.string.home_recent), category == PanelCategory.Recent, { pick(PanelCategory.Recent) }) }
                    item { Chip(stringResource(CoreR.string.favourites), category == PanelCategory.Favourites, { pick(PanelCategory.Favourites) }) }
                    items(groups, key = { it.id }) { g -> Chip(g.name, category == PanelCategory.Group(g.id), { pick(PanelCategory.Group(g.id)) }) }
                }
            }
            }
            AnimatedVisibility(
                open, enter = expandHorizontally(motion(), expandFrom = Alignment.Start) + fadeIn(motion()),
                exit = shrinkHorizontally(motion(), shrinkTowards = Alignment.Start) + fadeOut(motion()),
            ) {
                val ch = last ?: return@AnimatedVisibility
                Programmes(ch, data.schedule(ch, now), now, rowTop, onBack = { onProgrammesOf(null) }, onClose = onClose) { onDetails(Airing(ch, it)) }
            }
        }
    }
}

/** A channel's programmes, opening with the one on now [rowTop] down the panel, or as near as a list with no gap at its ends allows. */
@Composable
internal fun Programmes(ch: Channel, programmes: List<Programme>, now: Long, rowTop: Int, onBack: () -> Unit, onClose: () -> Unit, onOpen: (Programme) -> Unit) {
    val density = LocalDensity.current
    val top = TITLE + SIDE
    val down = (rowTop - with(density) { top.roundToPx() }).coerceAtLeast(0)
    Box(Modifier.width(LIST).fillMaxHeight().background(Theme.colors.surface.copy(alpha = 0.6f))) {
        // Made already at the programme on now, so nothing jumps as it opens.
        val scroll = remember(ch.id, rowTop) { LazyListState(firstAhead(programmes, now), -down) }
        if (programmes.isEmpty()) Box(Modifier.padding(top = TITLE)) { Empty(stringResource(CoreR.string.no_guide)) }
        else LazyColumn(state = scroll, contentPadding = PaddingValues(start = SIDE, end = SIDE, top = top, bottom = SIDE), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(programmes, key = { it.start }) { p ->
                PanelCard(
                    ch, p, now, highlight = p.isLive(now), dim = p.hasEnded(now), showLogo = false, onClick = { onOpen(p) },
                    onStill = { if (p.isLive(now)) Badge("● " + stringResource(CoreR.string.pill_live)) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().height(TITLE).background(Theme.colors.surface).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text(ch.name, Modifier.weight(1f).padding(8.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RoundButton(Icons.Filled.Close, stringResource(CoreR.string.close), onClose)
        }
    }
}

/** A small label in the corner of a still. */
@Composable
private fun Badge(text: String) = Text(
    text, Modifier.padding(4.dp).background(Color(0xB30B0B0D), CircleShape).padding(horizontal = 6.dp, vertical = 1.dp),
    color = Color(0xFFF4F4F5), style = MaterialTheme.typography.labelSmall,
)

/**
 * The one card of both lists, as on the TV: a picture with its progress, then title and time, the
 * logo at the right. [collapse] 0 is the whole card; 1 only the logo, which travels to the middle
 * as the rest fades.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PanelCard(
    ch: Channel, programme: Programme?, now: Long, highlight: Boolean, onClick: () -> Unit,
    onHold: (() -> Unit)? = null, dim: Boolean = false, showLogo: Boolean = true, collapse: () -> Float = { 0f },
    onStill: @Composable () -> Unit = {}, marks: @Composable () -> Unit = {},
) {
    val logo = 52.dp
    val edge = 8.dp
    Box(
        Modifier.fillMaxWidth().height(CARD).clip(MaterialTheme.shapes.medium).background(Theme.colors.surface)
            .combinedClickable(onClick = onClick, onLongClick = onHold),
    ) {
        Row(
            Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(LIST - SIDE * 2).height(CARD)
                .graphicsLayer { alpha = (1f - collapse() * 2.5f).coerceAtLeast(0f) }.padding(edge),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ChannelStill(ch, programme, now, Theme.colors.accent, 3.dp, Modifier.size(102.dp, 58.dp).clip(MaterialTheme.shapes.small), crossfade = true) { onStill() }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(programme?.title ?: ch.name, style = MaterialTheme.typography.titleSmall, color = if (dim) Theme.colors.textDim else Theme.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (programme != null) Detail(timeRange(programme.start, programme.end))
                    marks()
                }
            }
            if (showLogo) Spacer(Modifier.width(logo))
        }
        // What is playing (or, narrowed, whose programmes are open): a short accent bar at the left.
        if (highlight) Box(Modifier.align(Alignment.CenterStart).size(3.dp, 36.dp).clip(CircleShape).background(Theme.colors.accent))
        if (showLogo) Box(
            Modifier.matchParentSize().layout { m, c ->
                val from = edge.roundToPx()
                val middle = (c.maxWidth - logo.roundToPx()) / 2
                val end = from + ((middle - from) * collapse()).toInt()
                val width = (c.maxWidth - end).coerceAtLeast(0)
                val p = m.measure(c.copy(minWidth = width, maxWidth = width))
                layout(c.maxWidth, p.height) { p.place(0, 0) }
            },
            contentAlignment = Alignment.CenterEnd,
        ) { Logo(ch, Modifier.size(logo, 30.dp)) }
    }
}

/** Taps and swipes on a panel stay in it, not reaching the video behind. */
internal fun Modifier.pointerOpaque() = this.clickable(interactionSource = null, indication = null) {}
