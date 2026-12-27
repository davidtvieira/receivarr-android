package tv.receivarr.app.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.GraphicsMode
import tv.receivarr.app.support.FocusTest

/** Where the remote lands: the menu, the pages and coming back to them. */
class NavigationFocusTest : FocusTest() {
    private fun has(text: String) = assertTrue("focus on \"${focused()}\", not \"$text\"", focused().orEmpty().contains(text))
    private fun inMenu() = assertTrue("not in the menu: ${focusedAt()}", focusedAt().orEmpty().startsWith("14,"))
    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** From Home's first card to the menu item [down] places under Home, shown and entered. */
    private fun openPage(down: Int) {
        press(Key.DirectionLeft)
        press(Key.DirectionDown, down)
        press(Key.DirectionCenter)
        press(Key.DirectionRight)
    }

    @Test fun `the app opens on Home's first card`() {
        open { AppRoot() }
        has("LIVE")
    }

    @Test fun `Left from the page's edge reaches the menu, Right comes back to the same card`() {
        open { AppRoot() }
        press(Key.DirectionRight)
        val second = focusedId()
        assertNotEquals(null, second)
        press(Key.DirectionLeft)
        press(Key.DirectionLeft)
        inMenu()
        press(Key.DirectionLeft)
        has("Home") // the menu is open, with its names
        press(Key.DirectionRight)
        inMenu() // the first Right only closes it
        press(Key.DirectionRight)
        assertTrue(!focusedAt().orEmpty().startsWith("14,"))
    }

    @Test fun `a lower row is still focused after a visit to the menu`() {
        open { AppRoot() }
        press(Key.DirectionDown)
        val card = focusedId()
        press(Key.DirectionLeft)
        inMenu()
        press(Key.DirectionRight)
        assertEquals(card, focusedId())
    }

    @Test fun `Back to the menu from a card further along, and Right returns to it`() {
        open { AppRoot() }
        press(Key.DirectionRight)
        val card = focusedId()
        back()
        inMenu()
        press(Key.DirectionRight) // closes the open menu
        press(Key.DirectionRight)
        assertEquals(card, focusedId())
    }

    @Test fun `Explore also comes back to the row that was left`() {
        open { AppRoot() }
        openPage(down = 1) // Explore
        press(Key.DirectionDown)
        val card = focusedId()
        press(Key.DirectionLeft)
        inMenu()
        press(Key.DirectionRight)
        assertEquals(card, focusedId())
    }

    @Test fun `OK in the menu shows the page and stays, Right enters it`() {
        open { AppRoot() }
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        inMenu()
        press(Key.DirectionRight)
        has("LIVE") // inside Explore, on its first card
        assertTrue(!focusedAt().orEmpty().startsWith("14,"))
    }

    @Test fun `Back goes menu, Home, then asks before leaving with Stay focused`() {
        open { AppRoot() }
        openPage(down = 1) // Explore
        back()
        inMenu()
        back()
        has("LIVE") // Home again, on a card
        back()
        inMenu()
        back()
        has("Stay")
        press(Key.DirectionCenter)
        has("LIVE")
    }

    @Test fun `one press of the remote's Back opens the menu`() {
        open { AppRoot() }
        press(Key.DirectionRight)
        press(Key.Back)
        inMenu()
        press(Key.Back)
        has("Stay")
    }

    @Test fun `the Guide goes from its toolbar down to the grid and back up`() {
        open { AppRoot() }
        openPage(down = 2) // the Guide
        waitFor("the grid") { settle(); shown("Live Derby") }
        val top = focusedId()
        press(Key.DirectionDown)
        assertNotEquals(top, focusedId())
        has("Sport TV 1")
        press(Key.DirectionUp, 3)
        assertEquals(top, focusedId())
    }

    @Test fun `Search opens on its field`() {
        open { AppRoot() }
        openPage(down = 3)
        has("Search channels and programmes")
    }

    @Test fun `an empty Recordings page still has something focused`() {
        open { AppRoot() }
        openPage(down = 4)
        has("No recordings yet")
    }

    @Test fun `Down reaches every setting, and a question returns to the button that asked`() {
        open { AppRoot() }
        app.user.recordChannelOpened("1", null)
        press(Key.DirectionLeft)
        press(Key.DirectionDown, 8) // the last item: Settings
        press(Key.DirectionCenter)
        press(Key.DirectionRight)
        var steps = 0
        while (!focused().orEmpty().contains("Test connection") && steps++ < 20) press(Key.DirectionDown)
        has("Test connection")
        while (!focused().orEmpty().contains("Clear history") && steps++ < 20) press(Key.DirectionDown)
        has("Clear history")
        val asker = focusedId()
        press(Key.DirectionCenter)
        assertTrue(shown("Forget recently watched"))
        has("Cancel") // a stray OK never confirms
        press(Key.DirectionCenter)
        assertEquals(asker, focusedId())
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes
    @Test fun `the time of day is in the same place on every page`() {
        open { AppRoot() }
        fun clock() = compose.onAllNodes(SemanticsMatcher("a clock") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.any { Regex("\\d{1,2}:\\d{2}").matches(it.text) } == true
        }).fetchSemanticsNodes().map { it.boundsInRoot }.minBy { it.top }.let { "${it.top.toInt()} ${it.right.toInt()}" }
        val places = mutableListOf(clock())
        press(Key.DirectionLeft)
        repeat(PAGES_BELOW_HOME) {
            press(Key.DirectionDown)
            press(Key.DirectionCenter)
            places += clock()
        }
        assertEquals("top and right edge, page by page: $places", 1, places.distinct().size)
    }
}

private const val PAGES_BELOW_HOME = 4
