package tv.receivarr.app.ui

import tv.receivarr.app.core.player.MvLayout
import androidx.activity.ComponentDialog
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowDialog
import tv.receivarr.app.support.FocusTest
import tv.receivarr.app.ui.player.PlayerScreen

/** The remote over the picture: controls, the channel list, its categories and programmes. */
class PlayerFocusTest : FocusTest() {
    private fun has(text: String) = assertTrue("focus on \"${focused()}\", not \"$text\"", focused().orEmpty().contains(text))

    private fun watch() {
        signIn()
        await { withContext(Dispatchers.Main) { app.playback.play(channel("1")) } }
        show { PlayerScreen {} }
        repeat(2) { settle() }
    }

    private fun top() = focusedAt().orEmpty().substringAfter(',')

    @Test fun `OK brings the controls with Play focused, Back returns to the picture`() {
        watch()
        val picture = focusedId()
        // Entering a channel shows no menu, only the loading.
        assertEquals(0, compose.onAllNodesWithContentDescription("Pause", useUnmergedTree = true).fetchSemanticsNodes().size)
        press(Key.DirectionCenter, 2)
        has("Pause")
        back()
        back()
        assertEquals(picture, focusedId())
    }

    @Test fun `Right opens the details and Back leaves only the picture`() {
        watch()
        val picture = focusedId()
        press(Key.DirectionRight)
        assertTrue(focusedId() != picture)
        // The panel is a window of its own: Back goes to it, not to the activity.
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        settle()
        assertEquals(picture, focusedId())
        // No banner came up: Left still opens the list, and OK would bring the banner from here.
        assertEquals(0, compose.onAllNodesWithText("Pause", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithContentDescription("Pause", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test fun `the list opens on the channel, its programmes from the top with no gap, and Left returns`() {
        watch()
        press(Key.DirectionLeft)
        has("Sport TV 1")
        val row = focusedId()
        press(Key.DirectionRight)
        has("Live Derby") // what is on now
        val first = top().toFloat()
        press(Key.DirectionDown)
        has("Match Analysis")
        assertTrue("a list this short stays put: focus moves down it", top().toFloat() > first)
        press(Key.DirectionLeft)
        assertEquals(row, focusedId())
    }

    @Test fun `a category picked in the list is where focus goes, and where it opens again`() {
        watch()
        val picture = focusedId()
        press(Key.DirectionLeft, 2)
        has("Sports") // the current channel's category
        press(Key.DirectionDown)
        has("News")
        press(Key.DirectionCenter)
        has("News 24")
        press(Key.DirectionDown)
        has("Música")
        press(Key.DirectionCenter) // tune it
        assertEquals(picture, focusedId())
        press(Key.DirectionLeft)
        has("Música")
        back()
        assertEquals(picture, focusedId())
    }

    @Test fun `in multiview OK shows the controls of the screen being heard, with its channel list`() {
        watch()
        compose.runOnUiThread { app.multiview.setLayout(MvLayout.ROW) }
        settle()
        press(Key.DirectionCenter) // an empty screen asks for its channel
        assertEquals(1, app.multiview.state.value.active)
        has("Sport TV 1")
        press(Key.Back)
        compose.runOnUiThread { app.multiview.place(1, channel("2")) }
        settle()
        press(Key.DirectionCenter)
        settle()
        has("All channels") // nothing to pause on it
        assertEquals(0, compose.onAllNodesWithContentDescription("Pause", useUnmergedTree = true).fetchSemanticsNodes().size)
        press(Key.DirectionCenter)
        has(channel("2").name)
        press(Key.Back)
        press(Key.DirectionLeft) // the main screen
        press(Key.DirectionCenter)
        settle()
        has("Pause")
    }
}
