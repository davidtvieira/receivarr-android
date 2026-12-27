package tv.receivarr.app.ui.components

import tv.receivarr.app.core.ui.LogoLooks
import tv.receivarr.app.core.ui.LogoLook
import tv.receivarr.app.core.ui.initials
import tv.receivarr.app.core.ui.hsl
import tv.receivarr.app.core.ui.channelHue
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.ui.AppMotion
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme

/**
 * A channel's logo contained in its box, as it comes: nothing is drawn behind or around it.
 * Falls back to the name's initials on the channel tint.
 */
@Composable
fun ChannelLogo(
    channel: Channel,
    modifier: Modifier = Modifier,
    shape: Shape = Radii.control,
    initialsStyle: TextStyle = Theme.type.body,
    /** Told once the logo is loaded how it looks (its main colour) for a ground to match. */
    onLook: ((LogoLook) -> Unit)? = null,
    /** No logo: just the initials in light text, on whatever is behind (a card's own colour). */
    plainFallback: Boolean = false,
    /** No logo: the channel's name in its place (never both), not just its initials. */
    nameFallback: Boolean = false,
    /** Where the logo (or the name) sits in its box: centred, or at the start for a column of them. */
    align: Alignment = Alignment.Center,
) {
    val shown: (String) -> String = { if (nameFallback) channel.name else initials(it) }
    var failed by remember(channel.icon) { mutableStateOf(channel.icon.isNullOrBlank()) }
    val hue = channelHue(channel.name)
    // No logo, name asked for: just the name, plain text on one line ("…" when long), no box.
    if (failed && nameFallback) {
        Box(modifier, contentAlignment = align) {
            Text(
                channel.name, style = initialsStyle, fontWeight = FontWeight.SemiBold, color = Theme.colors.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    if (failed && plainFallback) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(shown(channel.name), style = initialsStyle, fontWeight = FontWeight.Bold, color = Color(0xFFF4F4F5), maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    if (failed) {
        Box(
            modifier.clip(shape).background(hsl(hue, 0.3f, 0.3f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(shown(channel.name), style = initialsStyle, fontWeight = FontWeight.Normal, color = hsl(hue, 0.3f, 0.9f), maxLines = if (nameFallback) 2 else 1, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
        }
        return
    }
    Box(modifier, contentAlignment = align) {
        val context = LocalContext.current
        // Built once per logo (not on every recomposition). Reading the pixels needs a software
        // bitmap: only asked for when someone listens. No crossfade when animations are off.
        val listens = onLook != null
        val version = imagesVersion.intValue
        val fades = AppMotion.on
        val request = remember(channel.icon, listens, version, fades) {
            ImageRequest.Builder(context).data(channel.icon).memoryCacheKey("${channel.icon}#$version").allowHardware(!listens)
                .crossfade(fades).build()
        }
        AsyncImage(
            model = request,
            contentDescription = channel.name,
            contentScale = ContentScale.Fit,
            alignment = align,
            onError = { failed = true },
            onSuccess = { st -> onLook?.invoke(LogoLooks.of(channel.icon, st.result.image)) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Bumped by [forgetImages]: logos on screen are asked for again. */
private val imagesVersion = mutableIntStateOf(0)

/** Drops every cached picture, so logos changed on the server (same address) are fetched anew. */
fun forgetImages(context: Context) {
    val loader = SingletonImageLoader.get(context)
    loader.memoryCache?.clear()
    LogoLooks.clear()
    imagesVersion.intValue++
}
