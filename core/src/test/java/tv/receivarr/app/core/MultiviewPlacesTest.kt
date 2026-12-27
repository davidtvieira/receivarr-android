package tv.receivarr.app.core

import tv.receivarr.app.core.model.Channel
import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.core.player.MultiviewState

class MultiviewPlacesTest {
    @Test fun `swapping moves a screen to the main place and back`() {
        val two = MultiviewState(extras = listOf(null))
        assertEquals(listOf(1, 0), two.swapped(1).places)
        assertEquals(listOf(0, 1), two.swapped(1).swapped(0).places)
    }

    @Test fun `places survive a change of layout`() {
        val swapped = MultiviewState(extras = listOf(null)).swapped(1)
        assertEquals(listOf(1, 0, 2, 3), swapped.placesFor(3))
        assertEquals(listOf(0), swapped.placesFor(0))
    }

    @Test fun `the screen being heard is the main one, an extra or an empty one`() {
        fun channel(id: String) = Channel(id, "Channel $id", num = 1, archiveDays = 0, groupId = "1", icon = null, epgId = null)
        val main = channel("1")
        val other = channel("2")
        val two = MultiviewState(extras = listOf(other, null))
        assertEquals(main, two.heard(main))
        assertEquals(other, two.copy(active = 1).heard(main))
        assertEquals(null, two.copy(active = 2).heard(main))
    }
}
