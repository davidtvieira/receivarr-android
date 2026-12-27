package tv.receivarr.app.ui.components

import tv.receivarr.app.core.thumbnail.picture
import tv.receivarr.app.core.ui.LogoLook
import tv.receivarr.app.core.ui.channelGradient
import tv.receivarr.app.core.ui.shortDate
import tv.receivarr.app.core.ui.dayOffset
import tv.receivarr.app.core.ui.initials
import tv.receivarr.app.core.ui.hsl
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * 16:9 programme card with the title and "13:06 – 15:03 · Channel" under it.
 * On now: live pill and progress along the bottom of the picture.
 */
@Composable
fun ProgrammeCard(
    channel: Channel,
    programme: Programme,
    now: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Int = 340,
    onLongClick: (() -> Unit)? = null,
    onFocus: () -> Unit = {},
    focusRequester: FocusRequester? = null,
    focusRules: (FocusProperties.() -> Unit)? = null,
    /** The play / info badge over the focused picture (off in the player's schedule row). */
    focusBadge: Boolean = true,
    /**
     * The channel's logo on the picture and its name under it. Off in the player's schedule
     * row (it's all one channel): the line under says the day instead, if not today.
     */
    showChannel: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val live = programme.isLive(now)
    Column(modifier.width(width.px), verticalArrangement = Arrangement.spacedBy(16.px)) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .longPress(onLongClick)
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .then(focusRules?.let { Modifier.focusProperties(it) } ?: Modifier)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                },
            shape = ClickableSurfaceDefaults.shape(Radii.programme),
            border = ClickableSurfaceDefaults.border(),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
            colors = ClickableSurfaceDefaults.colors(containerColor = Theme.colors.surface, focusedContainerColor = Theme.colors.surface),
        ) {
            Box(Modifier.fillMaxSize().background(channelGradient(channel))) {
                val picture = programme.picture
                if (picture != null) {
                    ProgrammeImage(picture, Modifier.fillMaxSize())
                } else {
                    ChannelLogo(channel, Modifier.align(Alignment.Center).size(120.px, 72.px), initialsStyle = Theme.type.h3)
                }
                if (picture != null && showChannel) {
                    // The channel's logo bare in the corner, over a short dark fade along the bottom.
                    Box(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.4f)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x990B0B0D)))),
                    )
                    ChannelLogo(
                        channel,
                        Modifier.align(Alignment.BottomEnd).padding(end = 12.px, bottom = 14.px).size(72.px, 40.px),
                    )
                }
                if (live) {
                    // On now: the LIVE label in the corner, and how far it has got along the bottom.
                    LivePill(Modifier.align(Alignment.TopStart).padding(10.px))
                    ProgressBar(
                        programme.progress(now),
                        Modifier.align(Alignment.BottomStart).fillMaxWidth(),
                        // Over a picture: light on a faint track, whatever the theme or accent.
                        height = 8, track = Color(0x40F4F4F5), fill = Color(0xF2F4F4F5),
                    )
                }
                // Play for what's on now; Info for what's coming up (OK opens its details).
                if (focused && focusBadge) {
                    Box(
                        Modifier.align(Alignment.Center).size(64.px).clip(CircleShape).background(Color(0xE6FAFAFA)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(if (live) Icons.Filled.PlayArrow else Icons.Outlined.Info, null, tint = Color(0xFF111318), modifier = Modifier.size(36.px)) }
                }
            }
        }
        Text(programme.title, style = Theme.type.cardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Theme.colors.text)
        val day = when (dayOffset(programme.start, now)) {
            0L -> null
            -1L -> stringResource(CoreR.string.yesterday)
            1L -> stringResource(CoreR.string.tomorrow)
            else -> shortDate(programme.start)
        }
        Text(
            if (showChannel) "${timeRange(programme.start, programme.end)} · ${channel.name}"
            else listOfNotNull(day, timeRange(programme.start, programme.end)).joinToString(" · "),
            style = Theme.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Theme.colors.muted,
        )
    }
}

/**
 * Square-ish channel tile: logo on a tint wash, name and what is on under it.
 * Long OK toggles the favourite star.
 */
@Composable
fun ChannelTile(
    channel: Channel,
    onNow: Programme?,
    favourite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Fixed width in design px; null fills the width it is given (grids). */
    width: Int? = 200,
    playing: Boolean = false,
    onFocus: () -> Unit = {},
    focusRequester: FocusRequester? = null,
    focusRules: (FocusProperties.() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val c = Theme.colors
    var look by remember(channel.icon) { mutableStateOf<LogoLook?>(null) }
    Column(
        modifier.then(if (width != null) Modifier.width(width.px) else Modifier.fillMaxWidth()),
        verticalArrangement = Arrangement.spacedBy(16.px),
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .longPress(onLongClick)
                .fillMaxWidth()
                .aspectRatio(1.25f)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .then(focusRules?.let { Modifier.focusProperties(it) } ?: Modifier)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                },
            shape = ClickableSurfaceDefaults.shape(Radii.tile),
            // No ring on focus (lift and glow); only the channel playing now keeps an accent ring.
            border = if (playing) {
                val ring = Border(BorderStroke(3.px, c.accent))
                ClickableSurfaceDefaults.border(border = ring, focusedBorder = ring)
            } else {
                ClickableSurfaceDefaults.border()
            },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
            // A soft shadow under the lifted tile.
            glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color(0x590B0B0D), 12.px)),
            colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
        ) {
            // The card takes the logo's main colour, slightly toned down; the logo alone (the name only when there's none).
            Box(Modifier.fillMaxSize().background(tileColor(look))) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ChannelLogo(
                        channel, Modifier.fillMaxSize(0.62f), initialsStyle = Theme.type.h3, nameFallback = true,
                        onLook = { look = it },
                        // No logo: the card keeps its default colour, with the initials big on it.
                        plainFallback = true,
                    )
                }
                if (favourite || focused) {
                    Icon(
                        if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = if (favourite) c.accent else c.muted,
                        modifier = Modifier.align(Alignment.TopEnd).padding(10.px).size(26.px),
                    )
                }
            }
        }
    }
}


/** A card ground from the logo: its main colour, slightly toned down; neutral grey for colourless logos. */
@Composable
private fun tileColor(look: LogoLook?): Color {
    // No logo (just the name): the theme's card colour, so the name reads in light and dark.
    if (look == null) return Theme.colors.surface
    // A colourless logo (often white marks): neutral dark grey under it.
    val hue = look.hue ?: return Color(0xFF3F3F46)
    return hsl(hue, 0.45f, 0.4f)
}

/**
 * OK held: [onLongClick] once, as soon as the remote repeats the key; the release that ends
 * it is swallowed, so it never also clicks (or picks from a menu the long press opened).
 * A short press is left to the card's own click.
 */
@Composable
fun Modifier.longPress(onLongClick: (() -> Unit)?): Modifier {
    if (onLongClick == null) return this
    var fired by remember { mutableStateOf(false) }
    return onPreviewKeyEvent { e ->
        val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
        if (!ok) return@onPreviewKeyEvent false
        when {
            // A new press starts clean (the last release may have gone to the opened menu).
            e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0 -> { fired = false; false }
            e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0 -> {
                if (!fired) {
                    fired = true
                    onLongClick()
                }
                true
            }
            e.type == KeyEventType.KeyUp && fired -> {
                fired = false
                true
            }
            else -> false
        }
    }
}
