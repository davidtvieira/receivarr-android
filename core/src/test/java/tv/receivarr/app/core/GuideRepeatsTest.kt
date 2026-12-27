package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.data.withoutRepeats
import tv.receivarr.app.core.model.Programme

/** A guide that lists one time twice must not reach the screens: their lists crash on it. */
class GuideRepeatsTest {
    @Test fun `two programmes at one time leave the longer one`() {
        val guide = mapOf("a" to listOf(Programme(0, 10, "short"), Programme(0, 30, "long"), Programme(30, 40, "next")))
        assertEquals(listOf("long", "next"), TvData(guide = guide).withoutRepeats().guide.getValue("a").map { it.title })
    }
}
