package tv.receivarr.mobile

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.core.data.PictureSize.FILL
import tv.receivarr.app.core.data.PictureSize.FIT
import tv.receivarr.app.core.data.PictureSize.STRETCH
import tv.receivarr.mobile.ui.after
import tv.receivarr.mobile.ui.on
import tv.receivarr.mobile.ui.pinched

/** A pinch on a 2:1 screen with a 16:9 picture. */
class PictureZoomTest {
    private val screen = Size(1800f, 900f)
    private val wide = 16 / 9f

    private fun same(width: Float, height: Float, size: Size) {
        assertEquals(width, size.width, 0.5f)
        assertEquals(height, size.height, 0.5f)
    }

    @Test fun `each size on the screen`() {
        same(1600f, 900f, FIT.on(screen, wide))
        same(1800f, 1012.5f, FILL.on(screen, wide))
        same(1800f, 900f, STRETCH.on(screen, wide))
        same(1800f, 900f, FILL.on(screen, 2f))
    }

    @Test fun `the picture follows the fingers, and stops at filling and at fitting`() {
        same(1680f, 945f, FIT.pinched(screen, wide, 1.05f))
        same(1800f, 1012.5f, FIT.pinched(screen, wide, 3f))
        same(1600f, 900f, FIT.pinched(screen, wide, 0.5f))
        same(1710f, 961.9f, FILL.pinched(screen, wide, 0.95f))
        same(1600f, 900f, FILL.pinched(screen, wide, 0.2f))
        same(1800f, 945f, STRETCH.pinched(screen, wide, 1.05f))
    }

    @Test fun `past half the way it goes on, before that it goes back`() {
        assertEquals(FIT, FIT.after(screen, wide, 1.04f))
        assertEquals(FILL, FIT.after(screen, wide, 1.08f))
        assertEquals(FILL, FILL.after(screen, wide, 0.97f))
        assertEquals(FIT, FILL.after(screen, wide, 0.92f))
        assertEquals(FILL, STRETCH.after(screen, wide, 1.5f))
        assertEquals(FIT, STRETCH.after(screen, wide, 0.5f))
        assertEquals(STRETCH, STRETCH.after(screen, wide, 1f))
    }

    @Test fun `a picture shaped like the screen still changes, with a clear pinch`() {
        assertEquals(FIT, FIT.after(screen, 2f, 1.1f))
        assertEquals(FILL, FIT.after(screen, 2f, 1.3f))
        assertEquals(FIT, FILL.after(screen, 2f, 0.7f))
    }
}
