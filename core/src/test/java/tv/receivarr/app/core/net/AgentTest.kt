package tv.receivarr.app.core.net

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentTest {
    @Test fun `says who it is`() {
        assertEquals("Receivarr/1.2.3", Agent().header("1.2.3"))
        assertEquals("My player", Agent(AgentKind.CUSTOM, " My player ").header("1"))
    }

    @Test fun `one's own text is always a valid header`() {
        assertEquals("ab", Agent(AgentKind.CUSTOM, "a\nb\u00e9").header("1"))
        assertEquals("Receivarr/1", Agent(AgentKind.CUSTOM, "\u00e9 ").header("1"))
    }
}
