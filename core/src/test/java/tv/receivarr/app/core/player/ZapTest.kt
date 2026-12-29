package tv.receivarr.app.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.receivarr.app.core.model.Channel

class ZapTest {
    private val order = listOf("a", "b", "c").mapIndexed { i, id -> Channel(id, id, i + 1, archiveDays = 0, groupId = "", icon = null, epgId = null) }

    @Test fun `goes round both ends and past what may not be opened`() {
        assertEquals("b", nextInOrder(order, "a", 1) { true }?.id)
        assertEquals("a", nextInOrder(order, "c", 1) { true }?.id)
        assertEquals("c", nextInOrder(order, "a", -1) { true }?.id)
        assertEquals("c", nextInOrder(order, "a", 1) { it.id != "b" }?.id)
    }

    @Test fun `stays when there is no other`() {
        assertNull(nextInOrder(order, "a", 1) { it.id == "a" })
        assertNull(nextInOrder(order.take(1), "a", 1) { true })
    }
}
