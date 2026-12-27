package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.core.data.mergeGuide
import tv.receivarr.app.core.model.Programme

class GuideMergeTest {
    private fun at(start: Long, title: String) = Programme(start = start, end = start + 10, title = title)

    @Test fun `a new guide adds to the old one without dropping it`() {
        val old = mapOf("1" to listOf(at(0, "too old"), at(20, "earlier"), at(30, "replaced")), "2" to listOf(at(30, "kept")))
        val merged = mergeGuide(old, mapOf("1" to listOf(at(30, "new"))), from = 15)
        assertEquals(listOf("earlier", "new"), merged.getValue("1").map { it.title })
        assertEquals(listOf("kept"), merged.getValue("2").map { it.title })
    }
}
