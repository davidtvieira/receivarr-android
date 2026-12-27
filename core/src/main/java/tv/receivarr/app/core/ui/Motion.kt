package tv.receivarr.app.core.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale

/**
 * The one motion of the TV and phone apps: every transition (fades, slides, panels opening, sizes, colours,
 * scrolls) runs for [DURATION] on the same curve, with no delays. Because they all match, an
 * animation that ends while another starts (a label shrinking on one button as it grows on
 * the next, a panel closing as another opens) moves as one: the first finishes exactly as
 * the second completes. Only the spinner keeps its own pace.
 * A build check on the TV app (checkMotion) refuses tween / spring and bare enter/exit transitions elsewhere.
 */
object Motion {
    /** The speed of everything, in milliseconds. */
    const val DURATION = 300

    /** Smooth out and in (Material's standard curve): quick to start, gentle to land. */
    val Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
}

/** The animation spec every transition uses: [Motion.DURATION] on [Motion.Easing]. */
fun <T> motion(): FiniteAnimationSpec<T> = tween(Motion.DURATION, easing = Motion.Easing)

/** How one page gives way to another: the old fades out as the new fades in. */
fun pageFade(): ContentTransform = fadeIn(motion()) togetherWith fadeOut(motion())

/**
 * Speed of every Compose animation in the app (fades, slides, focus growth; not the spinner):
 * 1 = normal, 0 = none, everything jumps to its end. The activity's recomposer carries it, so
 * every animation reads it each frame; the Animations setting switches it.
 */
object AppMotion : MotionDurationScale {
    override var scaleFactor: Float by mutableFloatStateOf(1f)

    /** The Animations setting. What an animation spec doesn't drive (image crossfades) asks here; the spinner always moves. */
    val on: Boolean get() = scaleFactor > 0f
}
