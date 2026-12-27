package tv.receivarr.app.ui.player

import tv.receivarr.app.core.ui.AppMotion
import tv.receivarr.app.core.ui.ChannelStill
import tv.receivarr.app.core.ui.timeRange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.History
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.components.ChannelLogo
import tv.receivarr.app.ui.components.LivePill
import tv.receivarr.app.ui.components.ProgrammeImage
import tv.receivarr.app.ui.components.ProgressBar
import tv.receivarr.app.core.ui.channelGradient
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

private val NOT_COLLAPSED: () -> Float = { 0f }

/** A programme in the channel's list, as the same card as a channel: picture, title, time, LIVE on now. */
@Composable
internal fun ProgrammeRow(ch: Channel, p: Programme, now: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PanelCard(
        ch, p, now, onClick, modifier,
        highlight = p.isLive(now), dim = p.hasEnded(now),
        topStart = { if (p.isLive(now)) LivePill() },
        showLogo = false,
    )
}

@Composable
internal fun CategoryRow(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Theme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(72.px),
        shape = ClickableSurfaceDefaults.shape(Radii.control),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) c.accentSoft else Color.Transparent,
            focusedContainerColor = c.surfaceFocus,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 18.px), contentAlignment = Alignment.CenterStart) {
            Text(text, style = Theme.type.cardTitle, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun PanelHeader(text: String) {
    Text(text, style = Theme.type.h3, color = Theme.colors.text, modifier = Modifier.padding(top = 8.px, bottom = 12.px, start = 6.px))
}

/**
 * A channel as the programme on now, as a card: its picture (the channel's colours without one) with
 * how far it has got, then its title and time, and the channel's logo at the right (its name only
 * without a logo). The channel number, catch-up and favourite marks sit on the picture.
 */
@Composable
internal fun PanelRow(
    ch: Channel,
    data: TvData,
    now: Long,
    playing: Boolean,
    favourite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    collapse: () -> Float = NOT_COLLAPSED,
    fullWidth: Int = 0,
    joined: Boolean = false,
    tab: Color = Color.Unspecified,
) {
    val c = Theme.colors
    val catchup = appContainer.session.config.collectAsState().value.catchup
    PanelCard(
        ch, data.onNow(ch, now), now, onClick, modifier, highlight = playing, dim = false,
        collapse = collapse, fullWidth = fullWidth, joined = joined, tab = tab,
        topStart = {
            Text(
                ch.num.toString(), style = Theme.type.pill, color = Color(0xFFF4F4F5),
                modifier = Modifier.clip(Radii.pill).background(Color(0x990B0B0D)).padding(horizontal = 10.px, vertical = 2.px),
            )
        },
        topEnd = {
            // Catch-up on this channel (and on the server): past programmes can be watched.
            if (catchup && ch.archiveDays > 0) Icon(Icons.Outlined.History, null, tint = c.textDim, modifier = Modifier.size(22.px))
            if (favourite) Icon(Icons.Filled.Star, null, tint = c.accent, modifier = Modifier.size(22.px))
        },
    )
}

/** The one card of both lists: a smallish picture with progress, then title and time, the logo at the right. */
@Composable
private fun PanelCard(
    ch: Channel,
    prog: Programme?,
    now: Long,
    onClick: () -> Unit,
    modifier: Modifier,
    highlight: Boolean,
    dim: Boolean,
    topStart: @Composable () -> Unit = {},
    topEnd: @Composable () -> Unit = {},
    /** Off in a channel's own programme list: the channel is already the one picked on the left. */
    showLogo: Boolean = true,
    /** 0 = the whole row; 1 = only the logo (the programme list is open beside it); between = fading. */
    collapse: () -> Float = NOT_COLLAPSED,
    /** The row's width when whole, kept while it narrows so its content doesn't reflow. */
    fullWidth: Int = 0,
    /** The channel whose programmes are open: square on the right, one block with that list. */
    joined: Boolean = false,
    /** The fill when [joined]: the programme list's, so the two read as one tab. */
    tab: Color = Color.Unspecified,
) {
    val c = Theme.colors
    // Changes only as the animation starts and ends.
    val collapsing by remember(collapse) { derivedStateOf { collapse() > 0f } }
    val tabbed = joined && collapsing
    // Only the joined card's fill follows the animation frame by frame.
    val fraction = if (tabbed && tab.isSpecified) collapse() else 0f
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(
            if (tabbed) RoundedCornerShape(topStart = 16.px, bottomStart = 16.px, topEnd = 0.px, bottomEnd = 0.px) else Radii.card,
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (tabbed && tab.isSpecified) lerp(c.surface, tab, fraction) else c.surface,
            focusedContainerColor = if (tabbed && tab.isSpecified) lerp(c.surfaceFocus, tab, fraction) else c.surfaceFocus,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (tabbed) 1f else 1.02f),
    ) {
        // Compact: a small picture at the left (number on it, progress under), then title and
        // time with the marks, then the logo; many channels fit on screen.
        // The channel / programme playing: a short accent bar at the left edge, nothing else.
        if (highlight) Box(Modifier.matchParentSize().padding(vertical = 28.px), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.fillMaxHeight().width(4.px).clip(Radii.pill).background(c.accent))
        }
        Row(
            (if (collapsing && fullWidth > 0) Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(fullWidth.px) else Modifier.fillMaxWidth())
                .graphicsLayer { alpha = ((0.4f - collapse()) / 0.4f).coerceIn(0f, 1f) }
                .padding(10.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.px),
        ) {
            ChannelStill(ch, prog, now, c.accent, 5.px, Modifier.size(160.px, 90.px).clip(Radii.control), crossfade = AppMotion.on) {
                Row(Modifier.padding(6.px), verticalAlignment = Alignment.CenterVertically) { topStart() }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.px)) {
                Text(prog?.title ?: ch.name, style = Theme.type.cardTitle, color = if (dim) c.textDim else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
                    if (prog != null) Text(timeRange(prog.start, prog.end), style = Theme.type.body, color = if (dim) c.muted else c.textDim, maxLines = 1)
                    topEnd()
                }
            }
            // The logo's place; the logo itself is drawn above, so it can travel.
            if (showLogo) Spacer(Modifier.size(84.px, 46.px))
        }
        // One logo for both shapes of the row: it rides the right edge as the row narrows, from its
        // place in the card to the middle of the narrow tile, while the rest fades out behind it.
        // Its place and size are worked out while laying out, not by recomposing the row.
        val edge = 10.px
        val shift = if (joined) 16.px + JOIN.px else 16.px
        val width = 84.px
        val height = 46.px
        val growWidth = 20.px
        val growHeight = 10.px
        if (showLogo) Box(
            Modifier.matchParentSize().layout { m, cons ->
                val end = (edge + shift * collapse()).roundToPx()
                val room = (cons.maxWidth - end).coerceAtLeast(0)
                val pl = m.measure(cons.copy(minWidth = room, maxWidth = room))
                layout(cons.maxWidth, pl.height) { pl.place(0, 0) }
            },
            contentAlignment = Alignment.CenterEnd,
        ) {
            val grown = Modifier.layout { m, _ ->
                val f = collapse()
                val pl = m.measure(Constraints.fixed((width + growWidth * f).roundToPx(), (height + growHeight * f).roundToPx()))
                layout(pl.width, pl.height) { pl.place(0, 0) }
            }
            ChannelLogo(ch, grown, initialsStyle = Theme.type.body, nameFallback = true)
        }
    }
}

/** Space between the panel's rows. */
internal const val CARD_GAP = 8

/** How far the open channel's tile reaches across to its programmes (the list's side padding). */
internal const val JOIN = 32
