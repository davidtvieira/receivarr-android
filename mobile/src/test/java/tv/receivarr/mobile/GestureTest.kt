package tv.receivarr.mobile

import android.app.Application
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tv.receivarr.mobile.ui.Levels
import tv.receivarr.mobile.ui.Swipe
import tv.receivarr.mobile.ui.playerGestures
import tv.receivarr.mobile.ui.playerTaps

/** The player's finger gestures, over the video view they sit on. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w800dp-h400dp-land")
class GestureTest {
    @get:Rule val compose = createComposeRule()

    private val levels = Levels(null)
    private var taps = 0
    private var holds = 0
    private val pinches = mutableListOf<Float>()
    private val ended = mutableListOf<Float>()

    private fun show(video: Boolean) = compose.setContent {
        Box(
            Modifier.fillMaxSize().testTag("player")
                .pointerInput(Unit) { detectTapGestures { taps++ } }
                .playerGestures(levels, onHold = { holds++ }, onPinch = { pinches += it }, onPinched = { ended += it }),
        ) {
            if (video) AndroidView({ PlayerView(it).apply { useController = false } }, Modifier.fillMaxSize())
        }
    }

    private fun holdAndDragUp(x: Float) {
        compose.onNodeWithTag("player").performTouchInput { down(Offset(width * x, height * 0.8f)) }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithTag("player").performTouchInput {
            repeat(10) { moveBy(Offset(0f, -height * 0.05f)) }
            up()
        }
        compose.waitForIdle()
    }

    @Test fun `holding a side and dragging changes its level`() {
        show(video = false)
        holdAndDragUp(0.1f)
        assertEquals(1, holds)
        assertNotNull(levels.shown)
        assertEquals(Swipe.BRIGHTNESS, levels.shown?.first)
        assertEquals(0, taps)
    }

    @Test fun `the video underneath does not take the drag`() {
        show(video = true)
        holdAndDragUp(0.9f)
        assertEquals(1, holds)
        assertEquals(Swipe.VOLUME, levels.shown?.first)
    }

    @Test fun `a double tap on a side rewinds or forwards, in the middle it does not`() {
        val skips = mutableListOf<Boolean>()
        compose.setContent { Box(Modifier.fillMaxSize().testTag("player").playerTaps({ taps++ }, { skips += it })) }
        for (x in listOf(0.1f, 0.9f, 0.5f)) {
            compose.onNodeWithTag("player").performTouchInput { doubleClick(Offset(width * x, height * 0.5f)) }
            compose.mainClock.advanceTimeBy(1_000)
        }
        compose.waitForIdle()
        assertEquals(listOf(false, true), skips)
        assertEquals(1, taps)
    }

    @Test fun `a pinch is told all along the way, and once when the fingers lift`() {
        show(video = true)
        compose.onNodeWithTag("player").performTouchInput {
            pinch(Offset(width * 0.45f, height * 0.5f), Offset(width * 0.3f, height * 0.5f), Offset(width * 0.55f, height * 0.5f), Offset(width * 0.7f, height * 0.5f))
        }
        compose.waitForIdle()
        assertTrue("grows with the fingers: $pinches", pinches.size > 3 && pinches == pinches.sorted())
        assertEquals(listOf(pinches.last()), ended)
        assertEquals(4f, ended.single(), 0.2f)
        assertEquals(0, taps + holds)
    }

    @Test fun `a swipe without holding changes nothing`() {
        show(video = false)
        compose.onNodeWithTag("player").performTouchInput {
            down(Offset(width * 0.1f, height * 0.8f))
            repeat(10) { moveBy(Offset(0f, -height * 0.05f)) }
            up()
        }
        compose.waitForIdle()
        assertNull(levels.shown)
    }
}
