package tv.receivarr.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import tv.receivarr.app.core.thumbnail.thumbnailRequest
import tv.receivarr.app.core.ui.AppMotion

/**
 * A programme's EPG picture covering its box: scaled evenly, centred, overflow cut off.
 * Squeezed stills are first restored to 16:9 unless that's switched off (see [thumbnailRequest]).
 */
@Composable
fun ProgrammeImage(url: String, modifier: Modifier = Modifier) {
    val request = thumbnailRequest(url, crossfade = AppMotion.on)
    AsyncImage(request, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
}
