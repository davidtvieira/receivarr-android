package tv.receivarr.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.thumbnail.KeptPictures
import tv.receivarr.app.core.thumbnail.Thumbnails
import tv.receivarr.app.core.thumbnail.Unsqueeze
import java.io.ByteArrayOutputStream

private const val WIDTH = 800
private const val HEIGHT = 450
/** How much of the card a logo may take: small enough to stay whole when Android cuts the picture square. */
private const val LOGO_SHARE = 0.5f
private const val DARK = 0xFF22252B.toInt()
private const val LIGHT = 0xFFF1F2F4.toInt()

/** The picture for the player's card: the programme's, else the whole channel logo in the middle of an even background. */
suspend fun cardArt(context: Context, channel: Channel, programme: Programme?): ByteArray? {
    programme?.image?.let { url ->
        val address = KeptPictures.address(url) ?: return@let
        val request = ImageRequest.Builder(context).data(address).diskCacheKey(url)
        if (Thumbnails.stretch.value) request.transformations(Unsqueeze)
        load(context, request)?.let { return packed(it, Bitmap.CompressFormat.JPEG) }
    }
    val icon = channel.icon?.takeIf { it.isNotBlank() } ?: return null
    val logo = load(context, ImageRequest.Builder(context).data(icon)) ?: return null
    return withContext(Dispatchers.Default) { packed(logoOnCard(logo), Bitmap.CompressFormat.PNG) }
}

private suspend fun load(context: Context, request: ImageRequest.Builder): Bitmap? =
    (SingletonImageLoader.get(context).execute(request.size(WIDTH, HEIGHT).allowHardware(false).build()) as? SuccessResult)?.image?.toBitmap()

private suspend fun packed(b: Bitmap, format: Bitmap.CompressFormat): ByteArray = withContext(Dispatchers.Default) {
    ByteArrayOutputStream().also { b.compress(format, 88, it) }.toByteArray()
}

internal fun logoOnCard(logo: Bitmap): Bitmap {
    val card = createBitmap(WIDTH, HEIGHT)
    val canvas = Canvas(card)
    canvas.drawColor(if (isDark(logo)) LIGHT else DARK)
    val scale = minOf(WIDTH * LOGO_SHARE / logo.width, HEIGHT * LOGO_SHARE / logo.height)
    val w = logo.width * scale
    val h = logo.height * scale
    canvas.drawBitmap(logo, null, RectF((WIDTH - w) / 2, (HEIGHT - h) / 2, (WIDTH + w) / 2, (HEIGHT + h) / 2), Paint(Paint.FILTER_BITMAP_FLAG))
    return card
}

/** Drawn in dark ink, so it would be lost on a dark card. */
private fun isDark(b: Bitmap): Boolean {
    val step = maxOf(1, minOf(b.width, b.height) / 32)
    var seen = 0
    var light = 0.0
    for (y in 0 until b.height step step) for (x in 0 until b.width step step) {
        val px = b.getPixel(x, y)
        if (px ushr 24 < 128) continue
        seen++
        light += ColorUtils.calculateLuminance(px or (0xFF shl 24))
    }
    return seen > 0 && light / seen < 0.06
}
