package tv.receivarr.mobile.ui

import androidx.compose.material.icons.filled.Star
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.core.data.missingCategories
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.foundation.layout.Column
import tv.receivarr.app.core.ui.RoundButton
import tv.receivarr.app.core.ui.Chip
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.padding
import tv.receivarr.app.core.data.categoryCounts
import tv.receivarr.app.core.util.fold
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.text.style.TextOverflow
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.screen.ExploreRow
import tv.receivarr.app.core.screen.ExploreViewModel

/** Explore, as on the TV: programmes from every channel, a row for each kind. */
@Composable
fun ExploreScreen(container: CoreContainer, onPlay: (Channel, List<Channel>) -> Unit) {
    val vm = viewModel(key = "explore-${container.session.setupCount}") { ExploreViewModel(container.tv, container.user) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<Airing?>(null) }
    var choosing by remember { mutableStateOf(false) }

    Page(stringResource(CoreR.string.nav_explore), actions = {
        Chip(stringResource(CoreR.string.home_fav_cats_link), false, { choosing = true }, Modifier.padding(end = 12.dp), icon = Icons.Filled.Star)
    }) {
        Detail(stringResource(CoreR.string.explore_sub), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        when {
            ui.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Loader() }
            ui.rows.isEmpty() -> Empty(stringResource(CoreR.string.explore_empty))
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                for (row in ui.rows) {
                    val title = if (row.kind == ExploreRow.Kind.GROUP) row.name else row.name.replaceFirstChar { it.uppercase() }
                    // On now plays; one still to start, or holding either, shows its details.
                    airingRow(row.key, title, row.items, ui.now, onHold = { picked = it }, favourite = row.favourite) { a ->
                        if (a.programme.isLive(ui.now)) onPlay(a.channel, container.tv.data.value.channels) else picked = a
                    }
                }
            }
        }
    }
    picked?.let { ProgrammeSheet(container, it, onPlay) { picked = null } }
    if (choosing) FavouriteCategories(container) { choosing = false }
}

/** The categories whose rows come first, in the order picked (they shape Home too). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FavouriteCategories(container: CoreContainer, onDismiss: () -> Unit) {
    val tv by container.tv.data.collectAsStateWithLifecycle()
    val user by container.user.data.collectAsStateWithLifecycle()
    var draft by remember { mutableStateOf(user.profile.favCats.distinctBy { it.lowercase() }) }
    val chosen = draft.map { it.lowercase() }.toSet()
    val counts = remember(tv.guide) { categoryCounts(tv.guide.values.asSequence().flatten()) }
    val all = counts.map { it.first }
    val programmes = counts.toMap()
    val missing = missingCategories(draft, all)
    var clearing by remember { mutableStateOf(false) }
    fun move(from: Int, to: Int) { draft = draft.toMutableList().apply { add(to, removeAt(from)) } }
    var query by remember { mutableStateOf("") }
    val found = all.filter { query.trim().fold() in it.fold() }
    ActionSheet(stringResource(CoreR.string.home_fav_cats_link), stringResource(CoreR.string.fav_cats_hint), onDismiss) {
        // The picked ones in their order: the first counts most.
        for ((i, cat) in draft.withIndex()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val gone = cat in missing
                    Text(
                        "${i + 1}. ${cat.replaceFirstChar { it.uppercase() }}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (gone) Theme.colors.text.copy(alpha = 0.45f) else Theme.colors.text,
                    )
                    if (gone) Detail(stringResource(CoreR.string.fav_cats_missing))
                }
                RoundButton(Icons.Outlined.KeyboardArrowUp, stringResource(CoreR.string.move_up), { move(i, i - 1) }, enabled = i > 0)
                RoundButton(Icons.Outlined.KeyboardArrowDown, stringResource(CoreR.string.move_down), { move(i, i + 1) }, enabled = i < draft.lastIndex)
                RoundButton(Icons.Outlined.Close, stringResource(CoreR.string.pin_remove), { draft = draft - cat })
            }
        }
        if (user.profile.favCats.isNotEmpty()) DangerButton(stringResource(CoreR.string.fav_cats_clear), { clearing = true }, Icons.Outlined.DeleteSweep)
        SearchField(query, { query = it }, stringResource(CoreR.string.fav_cats_search), Modifier.fillMaxWidth())
        if (found.isEmpty() && all.isNotEmpty()) Detail(stringResource(CoreR.string.fav_cats_no_match))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (cat in found) {
                val key = cat.lowercase()
                Chip(
                    "${cat.replaceFirstChar { it.uppercase() }} · ${programmes[cat]}", key in chosen,
                    { draft = if (key in chosen) draft.filterNot { it.lowercase() == key } else draft + cat },
                )
            }
        }
        ActionButton(stringResource(CoreR.string.save), { container.user.setFavouriteCategories(draft); onDismiss() }, Icons.Filled.Check, Modifier.fillMaxWidth())
    }
    if (clearing) Confirm(
        stringResource(CoreR.string.fav_cats_clear), stringResource(CoreR.string.fav_cats_clear_message), stringResource(CoreR.string.fav_cats_clear),
        danger = true, icon = Icons.Outlined.DeleteSweep,
        onConfirm = { clearing = false; container.user.setFavouriteCategories(emptyList()); onDismiss() }, onDismiss = { clearing = false },
    )
}
