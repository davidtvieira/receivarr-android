package tv.receivarr.app.ui.guide

import tv.receivarr.app.core.screen.found
import androidx.compose.runtime.mutableIntStateOf
import tv.receivarr.app.core.screen.GuideUi
import tv.receivarr.app.core.screen.GuideViewModel
import tv.receivarr.app.core.ui.rememberNow
import tv.receivarr.core.R as CoreR
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.key
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.data.ChannelFilter
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.util.HOUR_MS
import tv.receivarr.app.core.util.MINUTE_MS
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.appViewModel
import tv.receivarr.app.ui.components.Dropdown
import tv.receivarr.app.ui.components.TopBar
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/**
 * The Guide: one timeline from 12 h back to 24 h ahead, three hours on screen.
 * The grid is a single focus target that moves a cursor by time ([GuideNavigator]),
 * so the remote never jumps by geometry and thousands of blocks stay cheap.
 */
@Composable
fun GuideScreen(
    onPlay: (Channel, List<Channel>) -> Unit,
    onDetails: (Airing) -> Unit,
    entry: FocusRequester,
) {
    val container = appContainer
    val vm = appViewModel { GuideViewModel(it.tv, it.user, it.browse) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val loading by appContainer.tv.loading.collectAsState()
    val query by vm.query.collectAsStateWithLifecycle()
    val watching = container.playback.state.collectAsState().value.takeUnless { it.preview }?.channel?.id
    val now by rememberNow()
    val c = Theme.colors

    // The timeline is fixed when the page opens; the cursor lives inside it.
    val start = remember { System.currentTimeMillis() }
    val min = start - 12 * HOUR_MS
    val max = start + 24 * HOUR_MS
    var cursor by remember { mutableStateOf(GuideCursor(start - SPAN / 2, focusTime = start)) }
    var gridFocused by remember { mutableStateOf(false) }
    val nav = remember(ui) { GuideNavigator(ui.data, ui.channels, SPAN, min, max) }

    // Open on the channel being watched (or the first), on the programme on now.
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(ui.channels) {
        if (ui.channels.isEmpty()) return@LaunchedEffect
        if (!placed) {
            placed = true
            val row = ui.channels.indexOfFirst { it.id == watching }.coerceAtLeast(0)
            cursor = nav.now(cursor.copy(row = row), System.currentTimeMillis())
        } else if (cursor.row > ui.channels.lastIndex) {
            cursor = cursor.copy(row = ui.channels.lastIndex, programmeStart = null)
        }
    }
    // A search jumps to its first match, its start 30 min from the left edge; the buttons step through the rest.
    val found = remember(ui.matches, ui.channels) { ui.found(System.currentTimeMillis()) }
    var match by remember { mutableIntStateOf(0) }
    fun showMatch(i: Int) {
        val m = found.getOrNull(i) ?: return
        match = i
        cursor = GuideCursor((m.start - 30 * MINUTE_MS).coerceIn(min, max - SPAN), m.row, m.start, m.start)
    }
    LaunchedEffect(ui.query, found.firstOrNull()?.key) { match = 0; showMatch(0) }

    // Keep one row of room above and below the focused row.
    val list = rememberLazyListState()
    LaunchedEffect(cursor.row) {
        val info = list.layoutInfo
        val visible = info.visibleItemsInfo.filter { it.offset >= 0 && it.offset + it.size <= info.viewportEndOffset }
        if (visible.isEmpty()) return@LaunchedEffect list.scrollToItem((cursor.row - 1).coerceAtLeast(0))
        val first = visible.first().index
        val last = visible.last().index
        when {
            cursor.row - 1 < first -> list.animateScrollToItem((cursor.row - 1).coerceAtLeast(0))
            cursor.row + 1 > last -> list.animateScrollToItem((first + cursor.row + 1 - last).coerceAtMost(ui.channels.lastIndex))
        }
    }

    val viewOffset by animateFloatAsState((cursor.viewStart - min).toFloat(), motion(), label = "view")
    val viewStart = min + viewOffset.toLong()

    val longPress = remember { LongPress() }
    fun press(long: Boolean) {
        val ch = ui.channels.getOrNull(cursor.row) ?: return
        val p = nav.programme(cursor)
        when {
            long && p == null -> {
                container.toggleFavourite(ch.id)
            }
            p == null -> onPlay(ch, ui.channels)
            else -> onDetails(Airing(ch, p))
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(CoreR.string.nav_guide))
        GuideToolbar(
            entry = entry,
            query = query,
            onQuery = { vm.query.value = it },
            match = match.coerceAtMost(maxOf(found.lastIndex, 0)), matches = if (ui.query.isBlank()) 0 else found.size,
            onMatch = { showMatch(it.mod(found.size)) },
            groups = {
                Dropdown(
                    value = ui.filter,
                    options = listOf(ChannelFilter.All, ChannelFilter.Favourites) + ui.groups.map { ChannelFilter.Group(it.id) },
                    label = { groupLabel(it, ui) },
                    onSelect = { vm.select(it) },
                )
            },
            onEarlier = { cursor = nav.shift(cursor, -SPAN) },
            onNow = { cursor = nav.now(cursor, System.currentTimeMillis()) },
            onLater = { cursor = nav.shift(cursor, SPAN) },
        )

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(start = Safe.horizontal, end = Safe.horizontal, bottom = 24.px)
                .clip(Radii.card)
                .background(c.surface)
                .border(1.px, c.border, Radii.card)
                .onFocusChanged { gridFocused = it.isFocused }
                .guideKeys(
                    nav, current = { cursor }, enabled = ui.channels.isNotEmpty(), longPress = longPress,
                    move = { cursor = it },
                    onPress = ::press,
                    onInfo = { nav.programme(cursor)?.let { onDetails(Airing(ui.channels[cursor.row], it)) } },
                    onFavourite = { ui.channels.getOrNull(cursor.row)?.let { container.toggleFavourite(it.id) } },
                )
                // Up from the top row leaves the grid for the search field, its section's start.
                .focusProperties { up = entry }
                .focusable(),
        ) {
            GuideGrid(ui, loading, cursor, gridFocused, viewStart, now, watching, list)
        }
    }
}

@Composable
private fun groupLabel(f: ChannelFilter, ui: GuideUi): String = when (f) {
    ChannelFilter.All -> stringResource(CoreR.string.guide_all_groups)
    ChannelFilter.Favourites -> stringResource(CoreR.string.favourites)
    is ChannelFilter.Group -> ui.groups.firstOrNull { it.id == f.id }?.name ?: stringResource(CoreR.string.guide_all_groups)
}
