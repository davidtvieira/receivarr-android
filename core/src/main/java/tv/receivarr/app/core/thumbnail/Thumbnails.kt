package tv.receivarr.app.core.thumbnail

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.scale
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

/** How programme pictures are fitted, the same on the TV and the phone. */
object Thumbnails {
    /** The "stretch programme pictures" setting; kept up to date by the app's container. */
    val stretch = MutableStateFlow(true)
}

/** The request for a programme's picture, stretched or not as the setting says. */
@Composable
fun thumbnailRequest(url: String, crossfade: Boolean = false): ImageRequest {
    val context = LocalContext.current
    val stretch by Thumbnails.stretch.collectAsState()
    val where by KeptPictures.where.collectAsState()
    val address = remember(url, where) { KeptPictures.address(url, where) }
    return remember(url, stretch, crossfade, address) {
        ImageRequest.Builder(context).data(address).diskCacheKey(url).memoryCacheKey(url)
            .apply { if (stretch) transformations(Unsqueeze) }
            .crossfade(crossfade)
            .build()
    }
}

/**
 * iptv-epg.org serves 16:9 TV stills squeezed into 840×1040 (a round crest in one measures
 * 2.2× taller than wide). This stretches such a bitmap back to 16:9; any other passes untouched.
 * The size is all there is to go by, so a picture really drawn that shape is stretched too.
 */
object Unsqueeze : Transformation() {
    private const val SQUEEZED = 1040f / 840f

    override val cacheKey = "unsqueeze-16x9"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        if (abs(input.height.toFloat() / input.width - SQUEEZED) > 0.01f) return input
        return input.scale((input.height * 16f / 9f).roundToInt(), input.height)
    }
}
