package tv.receivarr.app.ui.player

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.launch
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.util.DAY_MS
import tv.receivarr.app.core.util.HOUR_MS
import tv.receivarr.app.ui.components.CentreBringIntoView
import tv.receivarr.app.ui.components.ProgrammeCard
import tv.receivarr.app.ui.components.section
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/**
 * The channel's schedule as picture cards, centred on [current]: what was on before it and
 * everything after. OK on any of them, the current one too, opens its details panel.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ProgrammeRail(
    channel: Channel,
    current: Programme,
    programmes: List<Programme>,
    now: Long,
    canReplay: Boolean,
    onOpen: (Programme) -> Unit,
    down: FocusRequester,
    currentFocus: FocusRequester,
) {
    // Earlier programmes always show (12 h back, or the whole catch-up window if longer); only
    // those still in catch-up can be replayed from their details.
    val from = now - maxOf(12 * HOUR_MS, if (canReplay) channel.archiveDays * DAY_MS else 0L)
    val shown = programmes.filter { it.start >= from || it.start == current.start }.ifEmpty { listOf(current) }
    val at = shown.indexOfFirst { it.start == current.start }.coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = at)
    // The focused card is a little wider than the rest; until one is focused, the current one.
    var focusedStart by remember { mutableLongStateOf(current.start) }
    val currentInView = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { currentInView.bringIntoView() }
    // The row is its own section: coming in from anywhere (Up from the buttons) lands on the
    // current programme, and leaving it puts the row back on the current programme.
    val scope = rememberCoroutineScope()
    var rowHadFocus by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().section(down = down)) {
        // Room each side so the first and last cards can come to the middle too.
        val side = (maxWidth - CARD_FOCUSED.px) / 2
        CompositionLocalProvider(LocalBringIntoViewSpec provides CentreBringIntoView) {
            // A fixed height that fits the focused (bigger) card: the row never changes height as
            // focus moves, so the header and everything above stay put.
            LazyRow(
                state = list,
                modifier = Modifier.height(RAIL_HEIGHT.px)
                    // Leaving: one smooth scroll back to the current programme (padding centres it).
                    .onFocusChanged { f ->
                        if (!f.hasFocus && rowHadFocus) {
                            focusedStart = current.start
                            scope.launch { list.animateScrollToItem(at) }
                        }
                        rowHadFocus = f.hasFocus
                    },
                horizontalArrangement = Arrangement.spacedBy(24.px),
                verticalAlignment = Alignment.Top,
                contentPadding = PaddingValues(start = side, end = side, top = 30.px, bottom = 4.px),
            ) {
                items(shown, key = { it.start }) { p ->
                    val isCurrent = p.start == current.start
                    val width by animateIntAsState(if (p.start == focusedStart) CARD_FOCUSED else CARD, motion(), label = "card")
                    ProgrammeCard(
                        channel, p, now,
                        onClick = { onOpen(p) },
                        focusBadge = false,
                        showChannel = false,
                        width = width,
                        onFocus = { focusedStart = p.start },
                        focusRequester = if (isCurrent) currentFocus else null,
                        modifier = Modifier
                            .then(if (isCurrent) Modifier.bringIntoViewRequester(currentInView) else Modifier)
                            .then(if (p.hasEnded(now) && !isCurrent) Modifier.alpha(0.7f) else Modifier),
                    )
                }
            }
        }
    }
}

private const val CARD = 340
private const val CARD_FOCUSED = 380
// Focused card: 16:9 picture (214) + gaps (2 × 16) + title (31) + time line (25), plus the
// row's padding (30 above, 4 below), with a little room to spare.
private const val RAIL_HEIGHT = 340
