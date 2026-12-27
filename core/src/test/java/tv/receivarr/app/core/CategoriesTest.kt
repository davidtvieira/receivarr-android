package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.core.data.categoryCounts
import tv.receivarr.app.core.model.Programme

class CategoriesTest {
    private fun programme(vararg categories: String) =
        Programme(start = 0, end = 1, title = "x", description = "", categories = categories.toList())

    @Test fun `the most common category first, then by name, one per spelling`() {
        val guide = sequenceOf(programme("Talk"), programme("News", " news "), programme("Football"), programme(""))
        assertEquals(listOf("News" to 2, "Football" to 1, "Talk" to 1), categoryCounts(guide))
    }
}
