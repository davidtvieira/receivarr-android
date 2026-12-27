package tv.receivarr.app.ui.player

import tv.receivarr.app.core.ui.firstAhead
import tv.receivarr.app.core.ui.schedule
import tv.receivarr.app.core.player.channels
import tv.receivarr.app.core.player.PanelCategory
import tv.receivarr.core.R as CoreR
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.first
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.util.DAY_MS
import tv.receivarr.app.core.util.HOUR_MS
import tv.receivarr.app.ui.components.CentreBringIntoView
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/**
 * Channel list sliding in over the video from the left, one category at a time (it opens on
 * the current channel's group). Left in the list opens the categories to its left: Recent,
 * Favourites, then the list's groups; OK picks one, Right or Back goes back to the channels.
 * Right on a channel lists its programmes to the right (OK: details; Left or Back: closes).
 * OK on a channel tunes it, zapping then going through that category.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelPanel(
    channels: List<Channel>,
    data: TvData,
    recents: List<String>,
    favourites: Set<String>,
    current: String?,
    now: Long,
    /** The categories column is open (Back closes it first). */
    categoriesOpen: Boolean,
    onCategoriesOpen: (Boolean) -> Unit,
    onTune: (Channel, List<Channel>) -> Unit,
    /** The category a channel was last picked from in this player (null: none yet), opened on again. */
    startCategory: PanelCategory? = null,
    /** A channel was picked from this category: remembered until the player closes. */
    onCategoryUsed: (PanelCategory) -> Unit = {},
    /** The channel whose programmes are listed on the right (Right on a channel); null: none. */
    programmesOf: String? = null,
    onProgrammesOf: (String?) -> Unit = {},
    /** OK on a programme in that list: its details. */
    onOpenProgramme: (Channel, Programme) -> Unit = { _, _ -> },
) {
    val c = Theme.colors
    val currentGroup = channels.firstOrNull { it.id == current }?.groupId
    var category by remember {
        mutableStateOf<PanelCategory>(startCategory ?: currentGroup?.let { PanelCategory.Group(it) } ?: PanelCategory.Recent)
    }
    val groups = remember(data.groups, channels) { data.groups.filter { g -> channels.any { it.groupId == g.id } } }
    val shown = category.channels(data, recents, favourites)

    val tab = panelTab()
    val listFocus = remember { FocusRequester() }
    val catFocus = remember { FocusRequester() }
    val list = rememberLazyListState()
    val focusIndex = shown.indexOfFirst { it.id == current }.coerceAtLeast(0)
    val catList = rememberLazyListState()
    val cats = listOf(PanelCategory.Recent, PanelCategory.Favourites) + groups.map { PanelCategory.Group(it.id) }
    // Scroll the row to focus into view first (a lazy list only composes what's on screen), let
    // it lay out, then focus it: otherwise focus stays behind the panel and the remote does nothing.
    // Focus returns to the channel whose programmes were open.
    var progOwner by remember { mutableStateOf<String?>(null) }
    val ownerFocus = remember { FocusRequester() }
    val progFocus = remember { FocusRequester() }
    val progChannel = programmesOf?.let(data::channel)
    val progs = remember(progChannel, data.guide) {
        progChannel?.let { data.schedule(it, now) }.orEmpty()
    }
    // What the programmes column last showed, kept through its closing animation.
    var shownProgChannel by remember { mutableStateOf<Channel?>(null) }
    var shownProgs by remember { mutableStateOf<List<Programme>>(emptyList()) }
    if (progChannel != null && (progChannel != shownProgChannel || progs != shownProgs)) {
        shownProgChannel = progChannel
        shownProgs = progs
    }
    // The programme list is made with its position already set (the programme on now level with the
    // channel's row it was opened from), so it is in place on the very first frame of opening and
    // nothing moves afterwards.
    var progKey by remember { mutableStateOf<String?>(null) }
    if (programmesOf != null && programmesOf != progKey) progKey = programmesOf
    val rowTop = remember(progKey) {
        val ownerIdx = shown.indexOfFirst { it.id == progKey }
        (list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == ownerIdx }?.offset ?: 0).coerceAtLeast(0)
    }
    val progList = remember(progKey) {
        LazyListState(firstAhead(progs, now) + 1, -rowTop) // after the header
    }
    LaunchedEffect(programmesOf) {
        if (programmesOf != null) {
            progOwner = programmesOf
            withFrameNanos { }
            runCatching { progFocus.requestFocus() }
        } else if (progOwner != null) {
            withFrameNanos { }
            runCatching { ownerFocus.requestFocus() }
        }
    }
    LaunchedEffect(categoriesOpen, category) {
        if (programmesOf != null) return@LaunchedEffect
        if (categoriesOpen) {
            catList.scrollToItem((cats.indexOf(category) + 1).coerceAtLeast(0), -200)
            withFrameNanos { }
            runCatching { catFocus.requestFocus() }
        } else {
            list.scrollToItem(if (shown.isEmpty()) 0 else focusIndex, -200)
            withFrameNanos { }
            runCatching { listFocus.requestFocus() }
        }
    }

    // Channels and categories: the focused row stays in the middle, the list moving under it.
    CompositionLocalProvider(LocalBringIntoViewSpec provides CentreBringIntoView) {
    Row(Modifier.fillMaxHeight().background(c.bg)) {
        AnimatedVisibility(categoriesOpen, enter = expandHorizontally(motion()) + fadeIn(motion()), exit = shrinkHorizontally(motion()) + fadeOut(motion())) {
            CategoriesColumn(
                cats, groups, category, catList, catFocus,
                onPick = { category = it; onCategoriesOpen(false) }, onClose = { onCategoriesOpen(false) },
            )
        }
        // With a channel's programmes open, the channel rows narrow to just their logos while the
        // programme list grows in beside them: the same motion for both, so it moves as one.
        val compact = programmesOf != null
        val listWidth = animateDpAsState((if (compact) 220 else 600).px, motion(), label = "listWidth")
        val collapsing = animateFloatAsState(if (compact) 1f else 0f, motion(), label = "collapse")
        // Read where it is drawn or laid out, so a frame of the animation doesn't recompose the rows.
        val collapse = remember(collapsing) { { collapsing.value } }
        LazyColumn(
            state = list,
            modifier = Modifier
                .focusProperties { canFocus = false }
                .layout { m, cons ->
                    val w = listWidth.value.roundToPx()
                    val pl = m.measure(cons.copy(minWidth = w, maxWidth = w))
                    layout(w, pl.height) { pl.place(0, 0) }
                }
                .fillMaxHeight()
                .onPreviewKeyEvent { e ->
                    if (!categoriesOpen && e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft) {
                        onCategoriesOpen(true); true
                    } else false
                }
                .padding(vertical = 48.px),
            contentPadding = PaddingValues(start = 32.px, end = 32.px, top = 16.px, bottom = 16.px),
            verticalArrangement = Arrangement.spacedBy(CARD_GAP.px),
        ) {
            if (shown.isEmpty()) {
                item {
                    // Still something to land on, so Left keeps reaching the categories.
                    CategoryRow(stringResource(CoreR.string.empty_channels), false, {}, Modifier.focusRequester(listFocus))
                }
            }
            itemsIndexed(shown, key = { _, ch -> ch.id }) { i, ch ->
                PanelRow(
                    ch, data, now, ch.id == current, ch.id in favourites, { onCategoryUsed(category); onTune(ch, shown) },
                    // progKey, not programmesOf: it stays while the list closes, so nothing jumps.
                    collapse = collapse, fullWidth = 536, joined = ch.id == progKey, tab = tab,
                    modifier = Modifier
                        // The joined row reaches across the list's padding to the programmes, one block.
                        .layout { m, cons ->
                            val extra = if (ch.id == progKey) (JOIN.px.roundToPx() * collapse()).toInt() else 0
                            val pl = m.measure(cons.copy(minWidth = cons.minWidth + extra, maxWidth = cons.maxWidth + extra))
                            layout(cons.maxWidth, pl.height) { pl.place(0, 0) }
                        }
                        .then(if (i == focusIndex) Modifier.focusRequester(listFocus) else Modifier)
                        .then(if (ch.id == progOwner) Modifier.focusRequester(ownerFocus) else Modifier)
                        // Right: this channel's programmes, as a list on the right.
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) {
                                onProgrammesOf(ch.id); true
                            } else false
                        },
                )
            }
        }
        AnimatedVisibility(progChannel != null, enter = expandHorizontally(motion(), expandFrom = Alignment.Start) + fadeIn(motion()), exit = shrinkHorizontally(motion(), shrinkTowards = Alignment.Start) + fadeOut(motion())) {
            // While closing, progChannel is already null: keep showing the last one so it animates out.
            val ch = shownProgChannel ?: return@AnimatedVisibility
            ProgrammesColumn(
                ch, shownProgs, now, progList, progFocus, rowTop,
                onOpen = onOpenProgramme, onClose = { onProgrammesOf(null) },
            )
        }
    }
    }
}
