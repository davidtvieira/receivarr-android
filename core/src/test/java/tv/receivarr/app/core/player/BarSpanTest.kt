package tv.receivarr.app.core.player

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.core.model.Programme

class BarSpanTest {
    private val match = Programme(start = 100, end = 200, title = "Match")

    @Test fun `with a guide the bar is as long as the programme`() =
        assertEquals(BarSpan(100, 200, 100, true), barSpan(match, 1_000, 1_000, 0, 0, 150, 150))

    @Test fun `without catch-up too, but it only goes back to what is held here`() =
        assertEquals(BarSpan(100, 200, 130, true), barSpan(match, 0, 0, 60, 20, 150, 150))

    @Test fun `with no guide live is at the far right, with catch-up or local rewind`() {
        assertEquals(BarSpan(90, 150, 90, false), barSpan(null, 60, 60, 0, 0, 150, 150))
        assertEquals(BarSpan(90, 150, 130, false), barSpan(null, 0, 0, 60, 20, 150, 150))
    }

    @Test fun `gone back in with no guide, the bar keeps its length, or grows to reach the picture`() {
        assertEquals(BarSpan(90, 150, 90, false), barSpan(null, 9_000, 60, 0, 0, 120, 150))
        assertEquals(BarSpan(50, 150, 50, false), barSpan(null, 9_000, 60, 0, 0, 50, 150))
    }
}
