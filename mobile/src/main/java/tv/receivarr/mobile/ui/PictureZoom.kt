package tv.receivarr.mobile.ui

import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.ui.geometry.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlin.math.abs
import tv.receivarr.app.core.data.PictureSize
import tv.receivarr.app.core.player.resizeMode

private const val RESIZE_MS = 250L

/** Sizes closer than this are the same one: the player view doesn't change for less either. */
private const val SAME = 0.01f

private infix fun Size.near(other: Size) =
    abs(width - other.width) <= other.width * SAME && abs(height - other.height) <= other.height * SAME

/** How large a picture of this [aspect] is drawn in [screen]. */
internal fun PictureSize.on(screen: Size, aspect: Float): Size {
    val byWidth = Size(screen.width, screen.width / aspect)
    val byHeight = Size(screen.height * aspect, screen.height)
    val wider = byWidth.height < byHeight.height
    return when (this) {
        PictureSize.STRETCH -> screen
        PictureSize.FIT -> if (wider) byWidth else byHeight
        PictureSize.FILL -> if (wider) byHeight else byWidth
    }
}

/** The picture under the fingers: [zoom] times the size it had, from the whole of it in sight to filling the screen. */
internal fun PictureSize.pinched(screen: Size, aspect: Float, zoom: Float): Size {
    val from = on(screen, aspect)
    val least = PictureSize.FIT.on(screen, aspect)
    val most = PictureSize.FILL.on(screen, aspect)
    return Size((from.width * zoom).coerceIn(least.width, most.width), (from.height * zoom).coerceIn(least.height, most.height))
}

/** What the picture settles on when the fingers lift: the size they were going for past half the way there, else the one it had. */
internal fun PictureSize.after(screen: Size, aspect: Float, zoom: Float): PictureSize {
    val goal = if (zoom > 1f) PictureSize.FILL else PictureSize.FIT
    val from = on(screen, aspect)
    val to = goal.on(screen, aspect)
    if (from near to) return after(zoom)
    val now = pinched(screen, aspect, zoom)
    val way = (now.width + now.height - from.width - from.height) / (to.width + to.height - from.width - from.height)
    return if (way >= 0.5f) goal else this
}

/** The same with nothing to see moving: a picture shaped like the screen, or Multiview's screens. */
internal fun PictureSize.after(zoom: Float): PictureSize = when {
    zoom > 1.15f -> PictureSize.FILL
    zoom < 0.87f -> PictureSize.FIT
    else -> this
}

/** A pinch on the player: the full-screen picture follows the fingers, then eases to the size it settles on. */
@OptIn(UnstableApi::class)
internal class PicturePinch {
    /** The full-screen picture; null while Multiview shows several. */
    var view: PlayerView? = null

    fun move(size: PictureSize, zoom: Float) {
        val view = view ?: return
        val surface = view.surface() ?: return
        val aspect = view.aspect() ?: return
        val to = size.pinched(view.screen, aspect, zoom)
        surface.scaleX = to.width / surface.width
        surface.scaleY = to.height / surface.height
    }

    /** The fingers lifted: the size to have from now on. Staying on the same one, the picture goes back to it. */
    fun end(size: PictureSize, zoom: Float): PictureSize {
        val view = view
        val aspect = view?.aspect()
        val next = if (view == null || aspect == null) size.after(zoom) else size.after(view.screen, aspect, zoom)
        if (next == size) view?.surface()?.settle()
        return next
    }
}

/**
 * A new picture size (a pinch, or the button), growing or shrinking into place: the surface is laid
 * out at its new size at once, drawn at the one it had and eased from there.
 */
@OptIn(UnstableApi::class)
internal fun PlayerView.resize(size: PictureSize) {
    if (resizeMode == size.resizeMode) return
    val surface = surface()
    val aspect = aspect()
    resizeMode = size.resizeMode
    if (surface == null || aspect == null) return
    val width = surface.width * surface.scaleX
    val height = surface.height * surface.scaleY
    // Laid out the same: nothing would say when.
    if (size.on(screen, aspect) near Size(surface.width.toFloat(), surface.height.toFloat())) return surface.settle()
    surface.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
        override fun onLayoutChange(v: View, left: Int, top: Int, right: Int, bottom: Int, oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
            v.removeOnLayoutChangeListener(this)
            if (right - left == 0 || bottom - top == 0) return
            v.scaleX = width / (right - left)
            v.scaleY = height / (bottom - top)
            v.settle()
        }
    })
}

private fun View.settle() {
    animate().scaleX(1f).scaleY(1f).setDuration(RESIZE_MS).start()
}

private val PlayerView.screen get() = Size(width.toFloat(), height.toFloat())

/** The picture's own shape; null before there is one. */
@OptIn(UnstableApi::class)
private fun PlayerView.aspect(): Float? = player?.videoSize
    ?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width * it.pixelWidthHeightRatio / it.height }

/** What the picture is drawn on, free to be drawn larger than its place (by default it is cut off there); null before it has a size. */
@OptIn(UnstableApi::class)
private fun PlayerView.surface(): View? = videoSurfaceView?.takeIf { width > 0 && height > 0 && it.width > 0 && it.height > 0 }?.also {
    it.animate().cancel()
    clipChildren = false
    (it.parent as? ViewGroup)?.clipChildren = false
}
