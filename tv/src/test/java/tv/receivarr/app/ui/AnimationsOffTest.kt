package tv.receivarr.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.robolectric.annotation.GraphicsMode
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.AppMotion
import tv.receivarr.app.core.ui.Spinner
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.support.AppTest
import tv.receivarr.app.ui.components.SidePanel
import tv.receivarr.app.ui.theme.ReceivarrTheme

/** With Animations off everything is where it ends within a few frames; on, it is still on its way. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnimationsOffTest : AppTest() {
    // As in MainActivity, where the recomposer carries it.
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>(effectContext = AppMotion)

    @After fun back() { await { app.settings.saveAnimations(true) }; waitFor("the setting") { AppMotion.on } }

    /** Through the setting itself, as the app reads it. */
    private fun setting(on: Boolean) {
        waitFor("the setting to be read") { AppMotion.on }
        await { app.settings.saveAnimations(on) }
        waitFor("the setting") { AppMotion.on == on }
    }

    /** How far left [tag] is a moment after [open], and once everything is long over. */
    private fun soonAndAtTheEnd(tag: String, open: () -> Unit): Pair<Float, Float> {
        compose.mainClock.advanceTimeBy(500)
        compose.runOnUiThread { open(); Snapshot.sendApplyNotifications() }
        // Frame by frame, as on a TV: each one is laid out before the next.
        repeat(5) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
        val soon = place(tag)
        compose.mainClock.advanceTimeBy(2_000)
        return soon to place(tag)
    }

    private fun place(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().let { it.left.value + it.top.value }

    private fun panel(scale: Float): Pair<Float, Float> {
        setting(on = scale > 0f)
        compose.mainClock.autoAdvance = false
        var open by mutableStateOf(false)
        compose.setContent { ReceivarrTheme(Look()) { if (open) SidePanel({}) { Box(Modifier.size(50.dp).testTag("in")) } } }
        return soonAndAtTheEnd("in") { open = true }
    }

    @Test fun `a panel in its own window slides in, unless off`() = panel(1f).let { (soon, end) -> assertTrue("$soon → $end", soon > end) }
    @Test fun `a panel in its own window is there at once when off`() = panel(0f).let { (soon, end) -> assertEquals(end, soon, 0.5f) }

    private fun inPlayer(scale: Float): Pair<Float, Float> {
        setting(on = scale > 0f)
        compose.mainClock.autoAdvance = false
        var open by mutableStateOf(false)
        compose.setContent { Box(Modifier.fillMaxSize()) { AnimatedVisibility(open, enter = slideInHorizontally(motion()) { it }) { Box(Modifier.size(300.dp).testTag("in")) } } }
        return soonAndAtTheEnd("in") { open = true }
    }

    @Test fun `a list over the picture slides in, unless off`() = inPlayer(1f).let { (soon, end) -> assertTrue("$soon → $end", soon > end) }
    @Test fun `a list over the picture is there at once when off`() = inPlayer(0f).let { (soon, end) -> assertEquals(end, soon, 0.5f) }

    private fun scrolled(scale: Float, byFocus: Boolean): Pair<Float, Float> {
        setting(on = scale > 0f)
        compose.mainClock.autoAdvance = false
        val far = FocusRequester()
        var go by mutableStateOf(false)
        compose.setContent {
            ReceivarrTheme(Look()) {
                val list = rememberLazyListState()
                LaunchedEffect(go) { if (go && !byFocus) list.animateScrollToItem(2) }
                LazyColumn(Modifier.height(200.dp), list) {
                    items(12) { i ->
                        Box(Modifier.height(if (byFocus) 190.dp else 90.dp).testTag("row$i")) { ActionButton("Row $i", {}, Icons.Filled.Add, modifier = if (i == 1) Modifier.focusRequester(far) else Modifier) }
                    }
                }
            }
        }
        return soonAndAtTheEnd(if (byFocus) "row1" else "row2") { if (byFocus) far.requestFocus() else go = true }
    }

    @Test fun `a list glides to where it is told, unless off`() = scrolled(1f, byFocus = false).let { (soon, end) -> assertTrue("$soon → $end", soon > end) }
    @Test fun `a list glides to what gets the focus, unless off`() = scrolled(1f, byFocus = true).let { (soon, end) -> assertTrue("$soon → $end", soon > end) }
    @Test fun `a list jumps to where it is told when off`() = scrolled(0f, byFocus = false).let { (soon, end) -> assertEquals(end, soon, 0.5f) }
    @Test fun `a list jumps to what gets the focus when off`() = scrolled(0f, byFocus = true).let { (soon, end) -> assertEquals(end, soon, 0.5f) }

    private fun spinnerTurns(scale: Float): Boolean {
        setting(on = scale > 0f)
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.testTag("spinner")) { Spinner(Color(0xFFA1A1AA), 60.dp) } }
        fun look() = compose.onNodeWithTag("spinner").captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(100)
        val first = look()
        compose.mainClock.advanceTimeBy(400)
        return !first.sameAs(look())
    }

    @Test fun `the spinner turns`() = assertTrue(spinnerTurns(1f))
    @Test fun `the spinner is the one thing that still moves when off`() = assertTrue(spinnerTurns(0f))
}
