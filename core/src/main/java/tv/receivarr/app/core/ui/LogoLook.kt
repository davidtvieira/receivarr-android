package tv.receivarr.app.core.ui

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlin.math.abs
import coil3.request.allowHardware
import coil3.request.SuccessResult
import coil3.request.ImageRequest
import coil3.SingletonImageLoader
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import coil3.Image
import coil3.toBitmap
import java.util.concurrent.ConcurrentHashMap

/** What a logo looks like, for a card to match: [hue] = its main colour, if any. The logo itself is always shown as it comes. */
data class LogoLook(val hue: Float?)

/** The logos seen so far, by address. */
object LogoLooks {
    private val known = ConcurrentHashMap<String, LogoLook>()

    operator fun get(url: String?): LogoLook? = known[url.orEmpty()]

    /** Reads the pixels, so the picture must have been loaded without hardware bitmaps. */
    fun of(url: String?, image: Image): LogoLook = known.getOrPut(url.orEmpty()) { lookOf(image.toBitmap()) }

    /** Reads a logo that may not be on screen; null when it can't be loaded. */
    suspend fun load(context: Context, url: String?): LogoLook? {
        if (url.isNullOrBlank()) return null
        known[url]?.let { return it }
        val request = ImageRequest.Builder(context).data(url).size(96).allowHardware(false).build()
        val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return null
        return withContext(Dispatchers.Default) { of(url, image) }
    }

    fun clear() = known.clear()
}

/**
 * One pass over a sample of the pixels, as on the web (lib/logoHue.js): the most used hue, in 15° buckets, among clearly
 * coloured pixels; transparent, black, white and grey ones don't count.
 */
private fun lookOf(b: Bitmap): LogoLook {
    val step = maxOf(1, minOf(b.width, b.height) / 48)
    var seen = 0
    var coloured = 0
    val buckets = FloatArray(24)
    for (y in 0 until b.height step step) for (x in 0 until b.width step step) {
        val px = b.getPixel(x, y)
        if (android.graphics.Color.alpha(px) < 128) continue
        seen++
        val red = android.graphics.Color.red(px) / 255f
        val green = android.graphics.Color.green(px) / 255f
        val blue = android.graphics.Color.blue(px) / 255f
        val max = maxOf(red, green, blue)
        val d = max - minOf(red, green, blue)
        val light = max - d / 2
        if (d < 0.2f || light < 0.12f || light > 0.9f) continue
        val saturation = d / (1 - abs(2 * light - 1))
        if (saturation < 0.35f) continue
        val sixth = when (max) {
            red -> (green - blue) / d
            green -> (blue - red) / d + 2
            else -> (red - green) / d + 4
        }
        buckets[((sixth * 60 + 360) % 360 / 15).toInt().coerceIn(0, 23)] += saturation
        coloured++
    }
    // A colour only counts if it is a real part of the logo, not a few stray pixels.
    if (seen == 0 || coloured < seen * 0.04f) return LogoLook(null)
    return LogoLook(buckets.indices.maxBy { buckets[it] } * 15f + 7f)
}
