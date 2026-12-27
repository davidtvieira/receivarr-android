package tv.receivarr.app.ui.player

import tv.receivarr.app.core.ui.firstAhead
import tv.receivarr.app.core.player.PanelCategory
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import tv.receivarr.app.core.model.Group
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * One card colour everywhere. The columns beside the channels (categories, programmes) sit a
 * step above the ground, and the channel whose programmes are open takes that step too: one tab.
 */
@Composable
internal fun panelTab(): Color = lerp(Theme.colors.bg, Theme.colors.surface, 0.5f)

/** The categories to the left of the channels: Recent, Favourites, then the groups. */
@Composable
internal fun CategoriesColumn(
    categories: List<PanelCategory>,
    groups: List<Group>,
    selected: PanelCategory,
    state: LazyListState,
    focus: FocusRequester,
    onPick: (PanelCategory) -> Unit,
    onClose: () -> Unit,
) {
    LazyColumn(
        state = state,
        modifier = Modifier
            .focusProperties { canFocus = false }
            .width(380.px)
            .fillMaxHeight()
            .background(panelTab())
            .onPreviewKeyEvent { e ->
                when {
                    e.type != KeyEventType.KeyDown -> false
                    e.key == Key.DirectionRight -> { onClose(); true }
                    // The left edge: Left does nothing (Back closes the list).
                    e.key == Key.DirectionLeft -> true
                    else -> false
                }
            }
            .padding(vertical = 48.px),
        contentPadding = PaddingValues(start = 28.px, end = 28.px, top = 16.px, bottom = 16.px),
        verticalArrangement = Arrangement.spacedBy(CARD_GAP.px),
    ) {
        item { PanelHeader(stringResource(CoreR.string.player_categories)) }
        items(categories, key = { it.toString() }) { cat ->
            val label = when (cat) {
                PanelCategory.Recent -> stringResource(CoreR.string.home_recent)
                PanelCategory.Favourites -> stringResource(CoreR.string.favourites)
                is PanelCategory.Group -> groups.firstOrNull { it.id == cat.id }?.name.orEmpty()
            }
            CategoryRow(
                label, cat == selected,
                onClick = { onPick(cat) },
                modifier = if (cat == selected) Modifier.focusRequester(focus) else Modifier,
            )
        }
    }
}

/**
 * A channel's programmes, to the right of the channels. The focused one stays [rowTop] down the
 * list, level with the channel's row it was opened from, but near the ends, where the list stops with no gap.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ProgrammesColumn(
    ch: Channel,
    progs: List<Programme>,
    now: Long,
    state: LazyListState,
    focus: FocusRequester,
    rowTop: Int,
    onOpen: (Channel, Programme) -> Unit,
    onClose: () -> Unit,
) {
    val density = LocalDensity.current
    val abovePx = with(density) { 16.px.toPx() } + rowTop
    val level = remember(abovePx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - abovePx
        }
    }
    val firstAhead = firstAhead(progs, now)
    CompositionLocalProvider(LocalBringIntoViewSpec provides level) {
    LazyColumn(
        state = state,
        modifier = Modifier
            .focusProperties { canFocus = false }
            .width(620.px)
            .fillMaxHeight()
            .background(panelTab())
            .onPreviewKeyEvent { e ->
                when {
                    e.type != KeyEventType.KeyDown -> false
                    e.key == Key.DirectionLeft -> { onClose(); true }
                    // The right edge: nothing further right, and the key must not close the list.
                    e.key == Key.DirectionRight -> true
                    else -> false
                }
            }
            .padding(vertical = 48.px),
        contentPadding = PaddingValues(start = 28.px, end = 28.px, top = 16.px, bottom = 16.px),
        verticalArrangement = Arrangement.spacedBy(CARD_GAP.px),
    ) {
        item { PanelHeader(ch.name) }
        if (progs.isEmpty()) {
            item { CategoryRow(stringResource(CoreR.string.no_guide), false, {}, Modifier.focusRequester(focus)) }
        }
        itemsIndexed(progs, key = { _, p -> p.start }) { i, p ->
            ProgrammeRow(
                ch, p, now, { onOpen(ch, p) },
                if (i == firstAhead) Modifier.focusRequester(focus) else Modifier,
            )
        }
    }
    }
}

