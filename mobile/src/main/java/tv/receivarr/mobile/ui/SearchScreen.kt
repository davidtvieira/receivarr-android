package tv.receivarr.mobile.ui

import tv.receivarr.app.core.thumbnail.picture
import tv.receivarr.app.core.ui.RoundButton
import tv.receivarr.app.core.ui.Chip
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.screen.SearchViewModel
import tv.receivarr.app.core.ui.dayLabel
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.mobile.R
import tv.receivarr.core.R as CoreR

/** As on the TV: channels, on now, coming up and earlier; a favourites filter; recent searches. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(container: CoreContainer, onPlay: (Channel, List<Channel>) -> Unit, active: Boolean = true) {
    val vm = viewModel(key = "search-${container.session.setupCount}") {
        SearchViewModel(container.tv, container.user, container.settings, container.session.config.value.catchup)
    }
    val query by vm.query.collectAsStateWithLifecycle()
    val favouritesOnly by vm.favouritesOnly.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val recent by vm.recentSearches.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<Airing?>(null) }
    // Favourites only filters a search: off until something is typed, and without favourites.
    val canFilter = query.isNotBlank() && ui.favourites.isNotEmpty()
    LaunchedEffect(canFilter) { if (!canFilter) vm.favouritesOnly.value = false }

    val field = remember { FocusRequester() }
    LaunchedEffect(active) { if (active) field.requestFocus() }

    Page(stringResource(CoreR.string.nav_search)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SearchField(
                query, { vm.query.value = it }, stringResource(CoreR.string.search_hint),
                Modifier.weight(1f).focusRequester(field), onSearch = { vm.rememberQuery() },
            )
            // Always there, so the field keeps its width; faded while there is nothing to filter.
            val on = favouritesOnly && canFilter
            RoundButton(
                if (on) Icons.Filled.Star else Icons.Outlined.StarOutline, stringResource(CoreR.string.favourites),
                { vm.favouritesOnly.value = !favouritesOnly }, Modifier.semantics { selected = on },
                tint = if (on) Theme.colors.accent else Theme.colors.muted, enabled = canFilter,
            )
        }
        if (query.isBlank() && recent.isNotEmpty()) {
            SectionTitle(stringResource(CoreR.string.search_recent))
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (q in recent) Chip(q, false, { vm.query.value = q }, icon = Icons.Outlined.History)
            }
        }
        if (ui.nothingFound) Empty(stringResource(CoreR.string.search_nothing, ui.query))
        else if (query.isNotBlank()) LazyColumn {
            if (ui.channels.isNotEmpty()) {
                item(key = "channels") { SectionTitle(stringResource(CoreR.string.search_channels)) }
                items(ui.channels, key = { "c${it.id}" }) { ch ->
                    val favourite = ch.id in ui.favourites
                    Entry(
                        ch.name, stringResource(R.string.channel_number, ch.num),
                        Modifier.clickable { vm.rememberQuery(); onPlay(ch, ui.channels) },
                        start = { Logo(ch, Modifier.size(64.dp, 36.dp)) },
                        end = {
                            RoundButton(
                                if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                stringResource(if (favourite) CoreR.string.fav_remove else CoreR.string.fav_add),
                                {
                                    container.toggleFavourite(ch.id)
                                },
                                tint = if (favourite) Theme.colors.accent else Theme.colors.muted,
                            )
                        },
                    )
                }
            }
            // On now plays; the others open their details.
            airings("n", CoreR.string.home_on_now, ui.onNow) { vm.rememberQuery(); onPlay(it.channel, container.tv.data.value.channels) }
            airings("u", CoreR.string.search_coming_up, ui.comingUp) { vm.rememberQuery(); picked = it }
            airings("e", CoreR.string.search_earlier, ui.earlier) { vm.rememberQuery(); picked = it }
        }
    }
    picked?.let { ProgrammeSheet(container, it, onPlay) { picked = null } }
}

private fun LazyListScope.airings(key: String, title: Int, list: List<Airing>, onPick: (Airing) -> Unit) {
    if (list.isEmpty()) return
    item(key = key) { SectionTitle(stringResource(title)) }
    items(list, key = { "$key${it.channel.id}-${it.programme.start}" }) { a ->
        val day = dayLabel(a.programme.start, LocalConfiguration.current.locales[0])
        Entry(a.programme.title, "${a.channel.name} · $day · ${timeRange(a.programme.start, a.programme.end)}", Modifier.clickable { onPick(a) }, start = { SmallPicture(a) })
    }
}

/** The programme's picture beside its name; without one, the channel's logo. */
@Composable
private fun SmallPicture(a: Airing) = Box(
    Modifier.size(96.dp, 54.dp).clip(MaterialTheme.shapes.small).background(Theme.colors.surface), contentAlignment = Alignment.Center,
) {
    val image = a.programme.picture
    if (image != null) ProgrammeStill(image, Modifier.fillMaxSize()) else Logo(a.channel, Modifier.size(64.dp, 36.dp))
}
