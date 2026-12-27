package tv.receivarr.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.util.HOUR_MS
import tv.receivarr.app.support.channel
import tv.receivarr.app.support.programme
import tv.receivarr.app.ui.guide.GuideCursor
import tv.receivarr.app.ui.guide.GuideNavigator

/** The Guide's remote: it moves by time, never by where things are drawn. */
class GuideNavigatorTest {
    private val h = HOUR_MS
    private val a = channel("1", epg = "a")
    private val b = channel("2", epg = "b")
    private val data = TvData(
        channels = listOf(a, b),
        guide = mapOf(
            "a" to listOf(programme(0, h, "a1"), programme(h, 2 * h, "a2"), programme(2 * h, 5 * h, "a3")),
            "b" to listOf(programme(0, 3 * h, "b1"), programme(3 * h, 5 * h, "b2")),
        ),
    )
    private val nav = GuideNavigator(data, listOf(a, b), span = 2 * h, min = 0, max = 6 * h)
    private fun name(c: GuideCursor) = nav.programme(c)?.title

    @Test fun `right and left step through one channel, then to its name`() {
        var c = nav.right(GuideCursor(viewStart = 0))
        assertEquals("a1", name(c))
        c = nav.right(c)
        assertEquals("a2", name(c))
        c = nav.right(c)
        assertEquals("a3", name(c))
        assertEquals("the timeline follows", 2 * h, c.viewStart)
        assertEquals("stays on the last", c, nav.right(c))
        c = nav.left(nav.left(nav.left(c)!!)!!)!!
        assertNull(c.programmeStart)
        assertNull("leaves the grid", nav.left(c))
    }

    @Test fun `up and down keep the time`() {
        val onA2 = nav.right(nav.right(GuideCursor(viewStart = 0)))
        val down = nav.down(onA2)
        assertEquals("b1", name(down))
        assertEquals("a2", name(nav.up(down)!!))
        assertNull("up from the first row leaves the grid", nav.up(onA2))
        assertEquals("down from the last stays", down, nav.down(down))
    }

    @Test fun `now centres the view and shifting stays inside the guide`() {
        val c = nav.now(GuideCursor(viewStart = 0, row = 1), now = 4 * h)
        assertEquals("b2", name(c))
        assertEquals(3 * h, c.viewStart)
        assertEquals(4 * h, nav.shift(c, 10 * h).viewStart)
        assertEquals(0L, nav.shift(c, -10 * h).viewStart)
    }
}
