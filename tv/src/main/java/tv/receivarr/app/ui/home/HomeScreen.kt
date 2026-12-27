package tv.receivarr.app.ui.home

import androidx.compose.foundation.layout.padding
import tv.receivarr.core.R as CoreR
import tv.receivarr.app.core.screen.HomeViewModel
import tv.receivarr.app.core.screen.Hero
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.ui.allChannelsProvider
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.appViewModel
import tv.receivarr.app.ui.components.Spinner
import tv.receivarr.app.ui.components.ProgrammeCard
import tv.receivarr.app.ui.components.ProgrammeMenu
import tv.receivarr.app.ui.components.Rail
import tv.receivarr.app.ui.components.railRules
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/**
 * Home: the big card fixed at the top, rows scrolling under its faded bottom.
 * Focusing a card shows that programme in the big card straight away.
 */
@Composable
fun HomeScreen(
    onPlay: (Channel, List<Channel>) -> Unit,
    onDetails: (Airing) -> Unit,
    entry: FocusRequester,
) {
    // Opening a channel from here zaps through all channels (read when played, not composed).
    val allChannels = allChannelsProvider()
    val vm = appViewModel { HomeViewModel(it.tv, it.user) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    var preview by remember { mutableStateOf<Airing?>(null) }
    var menuFor by remember { mutableStateOf<Airing?>(null) }

    @Composable
    fun CardMenu(a: Airing) = ProgrammeMenu(
        live = a.programme.isLive(ui.now),
        onWatch = { onPlay(a.channel, allChannels()) },
        onInfo = { onDetails(a) },
        onDismiss = { menuFor = null },
    )

    // The hero keeps its size; the rows scroll under it, one at a time.

    Column(Modifier.fillMaxSize()) {
        if (ui.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
            return@Column
        }
        // With programmes on now, focus lives in the rows: the page opens on the first card and Up
        // doesn't go to the hero (its buttons are hidden; long-press a card for its menu).
        val rowsOnly = ui.onNow.isNotEmpty()
        val spare = remember { FocusRequester() }
        val onNowFirst = if (rowsOnly) entry else remember { FocusRequester() }
        val comingFirst = remember { FocusRequester() }
        // With nothing focused, the hero shows the first of "A dar agora".
        val hero = (preview ?: ui.onNow.firstOrNull())?.let(Hero::Show) ?: ui.hero ?: return@Column
        // Live preview, unless turned off in Settings: a programme on now focused for 1.5 s plays in the hero, muted;
        // it stops when focus moves on or the page closes (opening it keeps the same stream).
        val playback = appContainer.playback
        val previews by appContainer.settings.livePreview.collectAsStateWithLifecycle(false) // false until read
        val target = preview?.takeIf { previews && it.programme.isLive(ui.now) }?.channel
        var previewing by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(target?.id) {
            previewing = null
            playback.stopPreview()
            if (target == null) return@LaunchedEffect
            delay(PREVIEW_MS)
            playback.preview(target)
            previewing = target.id
        }
        DisposableEffect(Unit) { onDispose { playback.stopPreview() } }
        HeroCard(
            hero, ui.now,
            previewing = previewing,
            onWatch = { a ->
                if (a.programme.isLive(ui.now)) onPlay(a.channel, allChannels()) else onDetails(a)
            },
            onInfo = onDetails,
            watchButton = if (rowsOnly) spare else entry,
            buttons = !rowsOnly,
            down = onNowFirst,
            modifier = Modifier.height(540.px).zIndex(1f),
        )
        val rows = rememberLazyListState()
        var row by remember { mutableIntStateOf(0) } // the row with focus, for the indicator
        val rowCount = 1 + (if (ui.comingUp.isNotEmpty()) 1 else 0)
        Box(Modifier.fillMaxWidth().weight(1f)) {
        LazyColumn(
            Modifier.fillMaxSize().fadeTop(32.px)
                // Remembers the row, which remembers the card: the page comes back to it.
                .focusRestorer()
                // Compose makes scrollable lists focusable themselves; on TV focus belongs to the cards.
                .focusProperties { canFocus = false },
            state = rows,
            contentPadding = PaddingValues(top = 32.px, bottom = 60.px),
            verticalArrangement = Arrangement.spacedBy(28.px),
        ) {
            item("on-now") {
                Rail(stringResource(CoreR.string.home_on_now), firstItem = onNowFirst) {
                    itemsIndexed(ui.onNow, key = { _, a -> a.channel.id }) { i, a ->
                        // The long-press menu opens on top of its card.
                        Box {
                            ProgrammeCard(
                                a.channel, a.programme, ui.now,
                                onClick = { onPlay(a.channel, allChannels()) },
                                focusRequester = if (i == 0) onNowFirst else null,
                                focusRules = railRules(i == ui.onNow.lastIndex, up = FocusRequester.Cancel, down = FocusRequester.Default.takeIf { ui.comingUp.isNotEmpty() }),
                                width = 280,
                                onFocus = { preview = a; row = 0 },
                                onLongClick = { menuFor = a },
                            )
                            if (menuFor == a) CardMenu(a)
                        }
                    }
                }
            }
            if (ui.comingUp.isNotEmpty()) item("coming-up") {
                Rail(stringResource(CoreR.string.home_coming_up), firstItem = comingFirst) {
                    itemsIndexed(ui.comingUp, key = { _, a -> "${a.channel.id}-${a.programme.start}" }) { i, a ->
                        // The long-press menu opens on top of its card.
                        Box {
                            ProgrammeCard(
                                a.channel, a.programme, ui.now,
                                onClick = { onDetails(a) },
                                focusRequester = if (i == 0) comingFirst else null,
                                focusRules = railRules(i == ui.comingUp.lastIndex, up = if (ui.onNow.isNotEmpty()) onNowFirst else entry, down = null),
                                width = 280,
                                onFocus = { preview = a; row = 1 },
                                onLongClick = { menuFor = a },
                            )
                            if (menuFor == a) CardMenu(a)
                        }
                    }
                }
            }
        }
            // More rows below / above: a slim pill per row at the left, the current one longer and bright.
            if (rowCount > 1) RowIndicator(rowCount, row, Modifier.align(Alignment.CenterStart).padding(start = 26.px))
        }
    }
}

/** Rows scrolling up under the hero fade out over [height] instead of being cut. */
private fun Modifier.fadeTop(height: Dp) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        // Only the mask's alpha matters (DstIn).
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0B0B0D)), startY = 0f, endY = height.toPx()),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun RowIndicator(count: Int, current: Int, modifier: Modifier = Modifier) {
    val slot = 20.px
    val gap = 6.px
    // The bright pill slides between the dim ones.
    val y by animateDpAsState((slot + gap) * current, motion(), label = "rowPill")
    Box(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            repeat(count) {
                Box(Modifier.width(4.px).height(slot).clip(Radii.pill).background(Theme.colors.muted.copy(alpha = 0.5f)))
            }
        }
        Box(Modifier.offset(y = y).width(4.px).height(slot).clip(Radii.pill).background(Theme.colors.text.copy(alpha = 0.9f)))
    }
}

private const val PREVIEW_MS = 1_500L
