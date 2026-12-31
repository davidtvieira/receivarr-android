package tv.receivarr.app.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MissingCategoriesTest {
    @Test fun `only what the guide no longer has`() =
        assertEquals(setOf("Rugby"), missingCategories(listOf("football", "Rugby"), listOf("Football ", "News")))

    @Test fun `an empty guide says nothing about them`() = assertEquals(emptySet<String>(), missingCategories(listOf("Rugby"), emptyList()))
}
