package tv.receivarr.app.ui.explore

import tv.receivarr.core.R as CoreR
import androidx.compose.material.icons.filled.Star
import tv.receivarr.app.core.screen.ExploreViewModel
import tv.receivarr.app.core.screen.ExploreRow
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.ui.allChannelsProvider
import tv.receivarr.app.ui.appViewModel
import tv.receivarr.app.core.ui.Chip
import tv.receivarr.app.ui.components.Spinner
import tv.receivarr.app.ui.components.ProgrammeCard
import tv.receivarr.app.ui.components.ProgrammeMenu
import tv.receivarr.app.ui.components.Rail
import tv.receivarr.app.ui.components.TopBar
import tv.receivarr.app.ui.components.railRules
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * Explore: programmes from every channel, by kind (see [ExploreViewModel]). On now plays; one
 * still to start, or Restart, opens its details (record, watch from the start).
 * The favourite categories button sets which category rows come first.
 */
@Composable
fun ExploreScreen(onPlay: (Channel, List<Channel>) -> Unit, onDetails: (Airing) -> Unit, entry: FocusRequester) {
    val allChannels = allChannelsProvider()
    val vm = appViewModel { ExploreViewModel(it.tv, it.user) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    var pickCats by remember { mutableStateOf(false) }
    // The programme whose long-press menu is open: the same one as on Home's cards.
    // Keyed by row too: the same programme in two rows is two cards.
    var menuFor by remember { mutableStateOf<Pair<String, Airing>?>(null) }
    if (pickCats) FavouriteCategoriesPanel(onDismiss = { pickCats = false })

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(CoreR.string.nav_explore))
        if (ui.loading) {
            Box(Modifier.fillMaxSize()) { Spinner(Modifier.align(Alignment.Center)) }
            return@Column
        }
        val tune = remember { FocusRequester() }
        // Rows come in 10 at a time; scrolling near the end adds 10 more.
        var limit by remember { mutableIntStateOf(PAGE) }
        val rows = ui.rows.take(limit)
        val listState = rememberLazyListState()
        LaunchedEffect(listState, ui.rows.size) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                .collect { last -> if (last >= rows.size - 3 && limit < ui.rows.size) limit += PAGE }
        }
        // Each row's first card; the first row's is the page's entry (Right from the menu lands there).
        val firsts = remember(rows.size, entry) { List(rows.size) { if (it == 0) entry else FocusRequester() } }
        Row(Modifier.padding(horizontal = Safe.horizontal), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(CoreR.string.explore_sub), style = Theme.type.body, color = Theme.colors.muted, modifier = Modifier.weight(1f))
            Chip(
                stringResource(CoreR.string.home_fav_cats_link), false, { pickCats = true },
                Modifier.focusRequester(tune).focusProperties { down = firsts.firstOrNull() ?: FocusRequester.Default }
                    .then(if (ui.rows.isEmpty()) Modifier.focusRequester(entry) else Modifier),
                icon = Icons.Filled.Star,
            )
        }
        if (ui.rows.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 80.px), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(CoreR.string.explore_empty), style = Theme.type.h2, color = Theme.colors.text)
            }
            return@Column
        }
        LazyColumn(
            // Lists are focusable themselves in Compose; on TV focus belongs to the cards.
            // The restorer remembers the row, which remembers the card: the page comes back to it.
            Modifier.fillMaxSize().focusRestorer().focusProperties { canFocus = false },
            state = listState,
            contentPadding = PaddingValues(top = 12.px, bottom = 60.px),
            verticalArrangement = Arrangement.spacedBy(12.px),
        ) {
            rows.forEachIndexed { r, row ->
                item(row.key) {
                    val first = firsts[r]
                    Rail(row.title(), firstItem = first, favourite = row.kind == ExploreRow.Kind.CATEGORY && row.favourite) {
                        itemsIndexed(row.items, key = { _, a -> a.channel.id + ":" + a.programme.start }) { i, a ->
                            val live = a.programme.isLive(ui.now)
                            Box {
                                ProgrammeCard(
                                    a.channel, a.programme, ui.now,
                                    onLongClick = { menuFor = row.key to a },
                                    // On now plays; one still to start opens its details.
                                    onClick = { if (live) onPlay(a.channel, allChannels()) else onDetails(a) },
                                    focusRequester = if (i == 0) first else null,
                                    focusRules = railRules(
                                        i == row.items.lastIndex,
                                        up = if (r == 0) tune else firsts[r - 1],
                                        down = firsts.getOrNull(r + 1),
                                    ),
                                    width = 280,
                                )
                                if (menuFor == (row.key to a)) ProgrammeMenu(
                                    live, onWatch = { onPlay(a.channel, allChannels()) }, onInfo = { onDetails(a) }, onDismiss = { menuFor = null },
                                )
                            }
                        }
                    }
                }
            }
            item("end") { Spacer(Modifier.height(1.px)) }
        }
    }
}

@Composable
private fun ExploreRow.title(): String = when (kind) {
    ExploreRow.Kind.CATEGORY -> name.replaceFirstChar { it.uppercase() }
    ExploreRow.Kind.GROUP -> name
}

private const val PAGE = 10
