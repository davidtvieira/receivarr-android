package tv.receivarr.app.ui.search

import tv.receivarr.core.R as CoreR
import tv.receivarr.app.core.screen.SearchViewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.ui.allChannelsProvider
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.appViewModel
import tv.receivarr.app.ui.components.ChannelMenu
import tv.receivarr.app.ui.components.ChannelTile
import tv.receivarr.app.core.ui.Chip
import tv.receivarr.app.ui.components.ProgrammeCard
import tv.receivarr.app.ui.components.Rail
import tv.receivarr.app.ui.components.TopBar
import tv.receivarr.app.ui.components.TvTextField
import tv.receivarr.app.ui.components.railRules
import tv.receivarr.app.ui.components.section
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** One rail of results; [requester] is its first card, for Up/Down between rails. */
private class Section(val title: Int, val requester: FocusRequester = FocusRequester())

/**
 * Search: a big field (the TV keyboard opens on OK), a favourites-only filter, then
 * results as rails: channels, on now, coming up, earlier with replay. Empty: recent searches.
 */
@Composable
fun SearchScreen(
    onPlay: (Channel, List<Channel>) -> Unit,
    onDetails: (Airing) -> Unit,
    entry: FocusRequester,
) {
    // Opening a channel from here zaps through all channels (read when played, not composed).
    val allChannels = allChannelsProvider()
    val container = appContainer
    val catchup = container.session.config.collectAsState().value.catchup
    val vm = appViewModel { SearchViewModel(it.tv, it.user, it.settings, catchup) }
    val searches by vm.recentSearches.collectAsStateWithLifecycle()
    // Opening a result keeps the search in the recent ones.
    val onPlay: (Channel, List<Channel>) -> Unit = { ch, list -> vm.rememberQuery(); onPlay(ch, list) }
    val onDetails: (Airing) -> Unit = { vm.rememberQuery(); onDetails(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    // The channel whose long-press menu is open.
    var menuFor by remember { mutableStateOf<String?>(null) }
    val query by vm.query.collectAsStateWithLifecycle()
    val favOnly by vm.favouritesOnly.collectAsStateWithLifecycle()

    fun toggle(ch: Channel) {
        container.toggleFavourite(ch.id)
    }

    // The rails present, in order, so each knows the rail above and below.
    val channels = remember { Section(CoreR.string.search_channels) }
    val onNow = remember { Section(CoreR.string.home_on_now) }
    val coming = remember { Section(CoreR.string.search_coming_up) }
    val earlier = remember { Section(CoreR.string.search_earlier) }
    val shown = buildList {
        if (ui.channels.isNotEmpty()) add(channels)
        if (ui.onNow.isNotEmpty()) add(onNow)
        if (ui.comingUp.isNotEmpty()) add(coming)
        if (ui.earlier.isNotEmpty()) add(earlier)
    }
    fun rules(s: Section, last: Boolean): FocusProperties.() -> Unit {
        val i = shown.indexOf(s)
        return railRules(last, up = if (i <= 0) entry else shown[i - 1].requester, down = shown.getOrNull(i + 1)?.requester)
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(CoreR.string.nav_search))
        val recentFirst = remember { FocusRequester() }
        val showRecent = query.isBlank() && searches.isNotEmpty()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Safe.horizontal)
                // Sections, not a grid: Down goes to the recent searches, else the first result rail's first card.
                .section(down = if (showRecent) recentFirst else shown.firstOrNull()?.requester),
            horizontalArrangement = Arrangement.spacedBy(20.px),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvTextField(
                value = query,
                onValueChange = { vm.query.value = it },
                label = "",
                placeholder = stringResource(CoreR.string.search_hint),
                imeAction = ImeAction.Search,
                onImeAction = vm::rememberQuery,
                outer = entry,
                search = true,
                modifier = Modifier.weight(1f),
            )
            // Favourites only filters a search: off (faded, not focusable) until something is typed,
            // and while there are no favourites; turning off also clears it.
            val favEnabled = query.isNotBlank() && ui.favourites.isNotEmpty()
            LaunchedEffect(favEnabled) { if (!favEnabled) vm.favouritesOnly.value = false }
            Chip(
                stringResource(CoreR.string.favourites), selected = favOnly && favEnabled,
                onClick = { vm.favouritesOnly.value = !favOnly }, icon = Icons.Outlined.StarOutline,
                enabled = favEnabled,
            )
        }
        // Empty field: the recent searches, as chips that search again.
        if (showRecent) {
            Column(Modifier.padding(horizontal = Safe.horizontal).padding(top = 28.px), verticalArrangement = Arrangement.spacedBy(14.px)) {
                Text(stringResource(CoreR.string.search_recent), style = Theme.type.h2, color = Theme.colors.text)
                Row(
                    Modifier.section(up = entry, down = shown.firstOrNull()?.requester),
                    horizontalArrangement = Arrangement.spacedBy(12.px),
                ) {
                    searches.forEachIndexed { i, q ->
                        Chip(q, selected = false, onClick = { vm.query.value = q }, icon = Icons.Outlined.History,
                            modifier = if (i == 0) Modifier.focusRequester(recentFirst) else Modifier)
                    }
                }
            }
        }
        if (ui.nothingFound) {
            Box(Modifier.fillMaxWidth().padding(top = 80.px), contentAlignment = Alignment.Center) {
                Text(stringResource(CoreR.string.search_nothing, ui.query), style = Theme.type.body, color = Theme.colors.muted)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().focusProperties { canFocus = false },
            contentPadding = PaddingValues(top = 12.px, bottom = 48.px),
            verticalArrangement = Arrangement.spacedBy(8.px),
        ) {
            val chSection = channels
            if (ui.channels.isNotEmpty()) item(key = "channels") {
                Rail(stringResource(chSection.title), firstItem = chSection.requester) {
                    itemsIndexed(ui.channels, key = { _, c -> c.id }) { i, ch ->
                        // Long press: a menu on top of the tile (watch, favourite).
                        Box {
                            ChannelTile(
                                ch, null, ch.id in ui.favourites,
                                onClick = { onPlay(ch, ui.channels) },
                                onLongClick = { menuFor = ch.id },
                                width = 180,
                                focusRequester = chSection.requester.takeIf { i == 0 },
                                focusRules = rules(chSection, i == ui.channels.lastIndex),
                            )
                            if (menuFor == ch.id) {
                                ChannelMenu(ch.id in ui.favourites, { onPlay(ch, ui.channels) }, { toggle(ch) }, onDismiss = { menuFor = null })
                            }
                        }
                    }
                }
            }
            programmeRail(onNow, ui.onNow, ui.now, ::rules) { a -> onPlay(a.channel, allChannels()) }
            programmeRail(coming, ui.comingUp, ui.now, ::rules, onDetails)
            programmeRail(earlier, ui.earlier, ui.now, ::rules, onDetails)
        }
    }
}

private fun LazyListScope.programmeRail(
    section: Section,
    items: List<Airing>,
    now: Long,
    rules: (Section, Boolean) -> (FocusProperties.() -> Unit),
    onClick: (Airing) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = section.title) {
        Rail(stringResource(section.title), firstItem = section.requester) {
            itemsIndexed(items, key = { _, a -> "${a.channel.id}-${a.programme.start}" }) { i, a ->
                ProgrammeCard(
                    a.channel, a.programme, now,
                    onClick = { onClick(a) },
                    width = 280,
                    focusRequester = section.requester.takeIf { i == 0 },
                    focusRules = rules(section, i == items.lastIndex),
                )
            }
        }
    }
}
