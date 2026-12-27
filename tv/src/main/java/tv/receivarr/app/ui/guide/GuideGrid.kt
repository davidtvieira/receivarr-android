package tv.receivarr.app.ui.guide

import androidx.compose.foundation.layout.wrapContentWidth
import tv.receivarr.app.core.screen.GuideUi
import tv.receivarr.app.core.screen.GuideViewModel
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.util.HOUR_MS
import tv.receivarr.app.core.util.MINUTE_MS
import tv.receivarr.app.ui.components.ChannelLogo
import tv.receivarr.app.ui.components.FOCUS_CONTENT
import tv.receivarr.app.ui.components.FOCUS_FILL
import tv.receivarr.app.ui.components.Spinner
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

internal const val SPAN = 3 * HOUR_MS
private const val TICK = 30 * MINUTE_MS
private val ROW = 104.px // room for the title and times at body size; fewer channels show
private val CHANNEL_COL = 208.px

/** The grid itself: the time header, a row per channel and the now line. */
@Composable
internal fun BoxWithConstraintsScope.GuideGrid(
    ui: GuideUi,
    loading: Boolean,
    cursor: GuideCursor,
    focused: Boolean,
    viewStart: Long,
    now: Long,
    watching: String?,
    list: LazyListState,
) {
    val c = Theme.colors
    val lineWidth = maxWidth - CHANNEL_COL
    val perMs = lineWidth / SPAN.toFloat()
    fun x(t: Long): Dp = perMs * (t - viewStart).toFloat()

    // Nothing to show yet: a spinner while it's being fetched, never an empty grid.
    if (ui.data.isEmpty || (ui.data.guide.isEmpty() && loading)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.px)) {
            if (loading || ui.data.channelsLoadedAt == 0L) {
                Spinner()
            } else {
                Text(stringResource(CoreR.string.empty_channels), style = Theme.type.body, color = c.muted)
            }
        }
        return
    }
    if (ui.channels.isEmpty()) {
        Text(
            stringResource(if (ui.query.isBlank()) CoreR.string.empty_channels else CoreR.string.search_nothing, ui.query),
            style = Theme.type.body, color = c.muted, modifier = Modifier.align(Alignment.Center),
        )
        return
    }

    Column(Modifier.fillMaxSize()) {
        Header(pluralStringResource(CoreR.plurals.guide_count, ui.total, ui.channels.size, ui.total), viewStart, now, ::x)
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().focusProperties { canFocus = false }) {
            itemsIndexed(ui.channels, key = { _, ch -> ch.id }) { i, ch ->
                val here = i == cursor.row && focused
                GuideRow(
                    channel = ch,
                    programmes = ui.data.programmes(ch),
                    viewStart = viewStart,
                    now = now,
                    x = ::x,
                    perMs = perMs,
                    watching = ch.id == watching,
                    favourite = ch.id in ui.favourites,
                    focusedStart = if (here) cursor.programmeStart else null,
                    cellFocused = here && cursor.programmeStart == null,
                    rowLit = here,
                    matches = ui.matches,
                )
            }
        }
    }
    // The now line, over the rows.
    if (now in viewStart..viewStart + SPAN) {
        Box(
            Modifier.offset(x = CHANNEL_COL + x(now) - 1.px, y = 0.dp).width(2.px).fillMaxHeight().background(c.danger.copy(alpha = 0.85f)),
        )
    }
}

/** Sticky header: how many channels are shown, then a tick every 30 minutes and the now chip. */
@Composable
private fun Header(count: String, viewStart: Long, now: Long, x: (Long) -> Dp) {
    val c = Theme.colors
    Row(Modifier.fillMaxWidth().height(44.px).background(c.surface)) {
        Box(Modifier.width(CHANNEL_COL).fillMaxHeight().padding(start = 24.px), contentAlignment = Alignment.CenterStart) {
            Text(count, style = Theme.type.body, color = c.muted, maxLines = 1)
        }
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            var t = viewStart - viewStart.mod(TICK) - TICK
            while (t < viewStart + SPAN + TICK) {
                Box(Modifier.offset(x = x(t)).fillMaxHeight().width(1.px).background(c.borderSoft))
                if (t >= viewStart) Text(hhmm(t), style = Theme.type.body, color = c.textDim, modifier = Modifier.offset(x = x(t) + 10.px).align(Alignment.CenterStart))
                t += TICK
            }
            if (now in viewStart..viewStart + SPAN) {
                Text(
                    hhmm(now), style = Theme.type.pill, color = Color(0xFFFBFBFC),
                    modifier = Modifier.align(Alignment.CenterStart).offset(x = x(now) - 26.px)
                        .clip(Radii.pill).background(c.danger).padding(horizontal = 8.px, vertical = 3.px),
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.px).background(c.borderSoft))
}

@Composable
private fun GuideRow(
    channel: Channel,
    programmes: List<Programme>,
    viewStart: Long,
    now: Long,
    x: (Long) -> Dp,
    perMs: Dp,
    watching: Boolean,
    favourite: Boolean,
    focusedStart: Long?,
    cellFocused: Boolean,
    rowLit: Boolean,
    matches: Set<String>,
) {
    val c = Theme.colors
    Row(
        Modifier.fillMaxWidth().height(ROW).background(if (watching) c.accentSoft else Color.Transparent),
    ) {
        // Channel cell: logo, name, catch-up and favourite marks.
        Row(
            Modifier
                .width(CHANNEL_COL)
                .fillMaxHeight()
                .background(
                    when {
                        cellFocused -> FOCUS_FILL
                        rowLit -> c.surfaceFocus
                        else -> Color.Transparent
                    },
                )
                .padding(start = 12.px, end = 10.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.px),
        ) {
            if (watching) Box(Modifier.offset(x = (-12).px).width(3.px).fillMaxHeight().background(c.accent))
            // Logos fit a fixed box (at most 96 × 26), centred in their space; icons keep fixed slots on the right.
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                ChannelLogo(channel, Modifier.widthIn(max = 96.px).height(26.px), initialsStyle = Theme.type.body, nameFallback = true)
            }
            // A fixed slot: empty without catch-up, so stars and logos line up on every row.
            Box(Modifier.size(24.px)) {
                if (channel.hasArchive) Icon(Icons.Outlined.History, null, tint = if (cellFocused) FOCUS_CONTENT else c.muted, modifier = Modifier.size(24.px))
            }
            Icon(
                if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline, null,
                tint = if (favourite) c.accent else if (cellFocused) FOCUS_CONTENT else c.muted, modifier = Modifier.size(24.px),
            )
        }
        // Timeline: only what is on screen, and an hour either side, is composed.
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            programmes.forEach { p ->
                if (p.end <= viewStart - HOUR_MS || p.start >= viewStart + SPAN + HOUR_MS) return@forEach
                Block(
                    p, channel, now,
                    focused = p.start == focusedStart,
                    match = GuideViewModel.key(channel, p.start) in matches,
                    // A programme already running at the left edge keeps its text in view.
                    lead = if (p.start < viewStart) perMs * (viewStart - p.start).toFloat() else 0.dp,
                    modifier = Modifier
                        .offset(x = x(p.start))
                        // Longer than the three hours on screen: its whole length, not cut to the row's.
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .width(maxOf(perMs * (p.end - p.start).toFloat() - 3.px, 8.px))
                        .fillMaxHeight()
                        .padding(vertical = 6.px),
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.px).background(c.borderSoft))
}

/** A programme: title on one line and its times; past faded, on now in the accent. */
@Composable
private fun Block(p: Programme, channel: Channel, now: Long, focused: Boolean, match: Boolean, lead: Dp, modifier: Modifier) {
    val c = Theme.colors
    val live = p.isLive(now)
    val past = p.end <= now
    val replayable = past && channel.canReplay(p, now)
    val (fill, ink) = when {
        focused -> FOCUS_FILL to FOCUS_CONTENT
        live -> c.accent to c.onAccent
        else -> c.tint to if (past && !replayable) c.muted else c.text
    }
    Column(
        modifier
            .clip(Radii.control)
            .background(fill)
            .then(if (match && !focused) Modifier.border(2.px, c.accent, Radii.control) else Modifier)
            .padding(start = 14.px + lead, end = 14.px),
        verticalArrangement = Arrangement.spacedBy(6.px, Alignment.CenterVertically),
    ) {
        Text(p.title, style = Theme.type.body, fontWeight = FontWeight.Medium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.px)) {
            if (replayable) Icon(Icons.Outlined.History, null, tint = ink.copy(alpha = 0.8f), modifier = Modifier.size(18.px))
            Text("${hhmm(p.start)} – ${hhmm(p.end)}", style = Theme.type.label, fontWeight = FontWeight.Normal,
                color = ink.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Clip)
        }
    }
}
