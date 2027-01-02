package tv.receivarr.mobile.ui

import tv.receivarr.app.core.thumbnail.picture
import tv.receivarr.app.core.ui.channelGradient
import tv.receivarr.app.core.ui.timeRange
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.ui.dayOffset
import tv.receivarr.app.core.ui.shortDate
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import tv.receivarr.app.core.model.Channel
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import tv.receivarr.app.core.thumbnail.thumbnailRequest
import tv.receivarr.app.core.model.Airing

/** A titled row of programme cards, side by side. */
fun LazyListScope.airingRow(
    key: String, title: String, airings: List<Airing>, now: Long,
    onHold: (Airing) -> Unit, favourite: Boolean = false, onClick: (Airing) -> Unit,
) {
    if (airings.isEmpty()) return
    item(key = key) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                if (favourite) Icon(Icons.Filled.Star, stringResource(CoreR.string.fav_category), Modifier.size(16.dp), tint = Theme.colors.accent)
            }
            // It opens on its first card and stays there as programmes end, until someone scrolls it.
            val row = rememberLazyListState()
            var touched by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(row) { row.interactionSource.interactions.collect { if (it is DragInteraction.Start) touched = true } }
            val first = airings.first().let { "${it.channel.id}-${it.programme.start}" }
            LaunchedEffect(first) { if (!touched) row.scrollToItem(0) }
            LazyRow(state = row, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(airings, key = { "${it.channel.id}-${it.programme.start}" }) { a -> AiringCard(a, now, { onClick(a) }, { onHold(a) }) }
            }
        }
    }
}

/** The programme's picture, with the channel's logo in its corner; without one, the logo on a card of its colour. [large]: the card at the top of Home. */
@Composable
fun Picture(a: Airing, modifier: Modifier, large: Boolean = false) {
    val logo = if (large) DpSize(96.dp, 52.dp) else DpSize(48.dp, 26.dp)
    Box(modifier.clip(MaterialTheme.shapes.medium).background(channelGradient(a.channel)), contentAlignment = Alignment.Center) {
        val image = a.programme.picture
        if (image != null) {
            ProgrammeStill(image, Modifier.fillMaxSize())
            // As on the TV and the web: the channel's logo in the corner, over a short dark fade along the bottom.
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.4f)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Ink.copy(alpha = 0.6f)))),
            )
            a.channel.icon?.let {
                AsyncImage(
                    it, a.channel.name, Modifier.align(Alignment.BottomEnd).padding(if (large) 14.dp else 8.dp).size(logo),
                    alignment = if (large) Alignment.BottomEnd else Alignment.Center, contentScale = ContentScale.Fit,
                )
            }
        } else Logo(a.channel, if (large) Modifier.size(160.dp, 90.dp) else Modifier.size(96.dp, 56.dp), overVideo = true)
    }
}

/** Scaled evenly and cropped; squeezed guide stills are first restored to 16:9 (see [thumbnailRequest]). */
@Composable
fun ProgrammeStill(url: String, modifier: Modifier = Modifier) {
    AsyncImage(thumbnailRequest(url), null, modifier.clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AiringCard(a: Airing, now: Long, onClick: () -> Unit, onHold: () -> Unit) {
    Column(Modifier.width(200.dp).combinedClickable(onClick = onClick, onLongClick = onHold), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val p = a.programme
        Box(contentAlignment = Alignment.Center) {
            Picture(a, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            if (p.isLive(now)) Box(Modifier.align(Alignment.TopStart).padding(6.dp)) { Pill(stringResource(CoreR.string.pill_live), Theme.colors.danger, Paper) }
            // What a tap does, as on the TV: play for what's on now, details for what's still to start.
            Box(Modifier.size(40.dp).clip(CircleShape).background(Paper.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                Icon(if (p.isLive(now)) Icons.Filled.PlayArrow else Icons.Outlined.Info, null, Modifier.size(24.dp), tint = Ink)
            }
        }
        if (p.isLive(now)) LinearProgressIndicator({ p.progress(now) }, Modifier.fillMaxWidth())
        Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val day = when (dayOffset(p.start, now)) {
            0L -> null
            -1L -> stringResource(CoreR.string.yesterday)
            1L -> stringResource(CoreR.string.tomorrow)
            else -> shortDate(p.start)
        }
        Detail(a.channel.name)
        Detail(listOfNotNull(day, timeRange(p.start, p.end)).joinToString(" · "))
    }
}

/** A channel's logo as it comes, or its name when it has none. [overVideo]: the name in light text, whatever the theme. */
@Composable
fun Logo(channel: Channel, modifier: Modifier = Modifier, overVideo: Boolean = false) {
    var failed by remember(channel.icon) { mutableStateOf(channel.icon.isNullOrBlank()) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (failed) Text(
            channel.name, style = MaterialTheme.typography.labelMedium, color = if (overVideo) Paper else Theme.colors.text,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        else AsyncImage(channel.icon, channel.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, onError = { failed = true })
    }
}
