package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.minutesLabel
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.screen.Hero
import tv.receivarr.app.core.screen.HomeViewModel
import tv.receivarr.mobile.R

/** Home, as on the TV: a featured programme, then what's on now and coming up. */
@Composable
fun HomeScreen(container: CoreContainer, onPlay: (Channel, List<Channel>) -> Unit) {
    val vm = viewModel(key = "home-${container.session.setupCount}") { HomeViewModel(container.tv, container.user) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<Airing?>(null) }
    fun watch(a: Airing) = onPlay(a.channel, container.tv.data.value.channels)

    Page(stringResource(R.string.app_name)) {
        if (ui.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Loader() }
            return@Page
        }
        val onNow = stringResource(CoreR.string.home_on_now)
        val comingUp = stringResource(CoreR.string.home_coming_up)
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item(key = "hero") {
                when (val hero = ui.hero) {
                    is Hero.Show -> Featured(hero.airing, ui.now, onWatch = { watch(hero.airing) }, onInfo = { picked = hero.airing })
                    is Hero.Welcome -> Text(
                        pluralStringResource(R.plurals.welcome_channels, hero.channelCount, hero.channelCount),
                        Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium,
                    )
                    null -> {}
                }
            }
            // A tap on something on now plays it; holding it, or a later one, shows its details.
            airingRow("now", onNow, ui.onNow, ui.now, onHold = { picked = it }, onClick = ::watch)
            airingRow("next", comingUp, ui.comingUp, ui.now, onHold = { picked = it }) { picked = it }
        }
    }
    picked?.let { ProgrammeSheet(container, it, onPlay) { picked = null } }
}

/** The big card; on a wide screen it doesn't stretch edge to edge. */
@Composable
private fun Featured(a: Airing, now: Long, onWatch: () -> Unit, onInfo: () -> Unit) {
    val p = a.programme
    // The card is the button: a tap watches it (or says what it is, before it starts), holding it shows its details.
    val tap = Modifier.combinedClickable(
        onClickLabel = stringResource(if (p.isLive(now)) CoreR.string.watch else CoreR.string.more_info),
        onLongClickLabel = stringResource(CoreR.string.more_info),
        onLongClick = onInfo,
        onClick = if (p.isLive(now)) onWatch else onInfo,
    )
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().then(tap).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Picture(a, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Logo(a.channel, Modifier.size(64.dp, 36.dp))
            Column(Modifier.weight(1f)) {
            Text(p.title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Detail("${a.channel.name} · ${clock(p.start)} – ${clock(p.end)}")
            }
        }
        // The bar and both description lines keep their room, so the buttons never move.
        Row(
            Modifier.alpha(if (p.isLive(now)) 1f else 0f),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LinearProgressIndicator({ p.progress(now) }, Modifier.weight(1f))
            Detail(stringResource(CoreR.string.time_left, minutesLabel(p.minutesLeft(now))))
        }
        Text(
            p.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}
