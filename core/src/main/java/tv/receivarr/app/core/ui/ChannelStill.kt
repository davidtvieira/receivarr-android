package tv.receivarr.app.core.ui

import tv.receivarr.app.core.thumbnail.picture
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.thumbnail.thumbnailRequest
import tv.receivarr.app.core.util.DAY_MS
import tv.receivarr.app.core.util.HOUR_MS

// What the player's channel list and a channel's programmes share between the TV and the phone.

/**
 * The picture of a row in those lists: the programme's still, the channel's colours without one,
 * and how far a programme on now has got along the bottom.
 */
@Composable
fun ChannelStill(
    channel: Channel, programme: Programme?, now: Long, accent: Color, barHeight: Dp,
    modifier: Modifier = Modifier, crossfade: Boolean = false, overlay: @Composable () -> Unit = {},
) {
    Box(modifier.background(channelGradient(channel))) {
        programme?.picture?.let { AsyncImage(thumbnailRequest(it, crossfade), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        overlay()
        if (programme != null && programme.isLive(now)) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(barHeight).clip(CircleShape).background(Color(0x40F4F4F5))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(programme.progress(now).coerceIn(0f, 1f)).clip(CircleShape).background(accent))
            }
        }
    }
}

/** No picture: the channel's colour (its logo's, or one from its name) as a 135° gradient. */
@Composable
fun channelGradient(channel: Channel): Brush {
    val context = LocalContext.current
    val look by produceState(LogoLooks[channel.icon], channel.icon) { value = LogoLooks.load(context, channel.icon) }
    val h = look?.hue ?: channelHue(channel.name)
    return Brush.linearGradient(listOf(hsl(h, 0.3f, 0.24f), hsl(h + 20, 0.3f, 0.16f)))
}

/** A channel's programmes as its list shows them: from half a day back (or all its catch-up) onwards. */
fun TvData.schedule(channel: Channel, now: Long): List<Programme> {
    val from = now - maxOf(12 * HOUR_MS, channel.archiveDays * DAY_MS)
    return programmes(channel).filter { it.end > from }
}

/** Where that list opens: the programme on now, else the next one. */
fun firstAhead(programmes: List<Programme>, now: Long) =
    programmes.indexOfFirst { it.isLive(now) || it.start > now }.coerceAtLeast(0)
