package tv.receivarr.app.core.tailnet

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.core.net.LocalProxy

class RouteTest {
    @Test fun `connected, the proxy is used`() {
        assertEquals(4000, proxyPort("Running", signedIn = true, port = 4000))
        assertEquals(4000, proxyPort("Running", signedIn = false, port = 4000))
    }

    @Test fun `once signed in there is no way round it`() {
        listOf("Off", "Starting", "NoState", "NeedsLogin", "NeedsMachineAuth", "Stopped", "Failed: x").forEach {
            assertEquals(it, LocalProxy.BLOCKED, proxyPort(it, signedIn = true, port = 4000))
        }
        assertEquals(LocalProxy.BLOCKED, proxyPort("Running", signedIn = true, port = 0))
    }

    @Test fun `before the first sign-in home is reached as usual`() {
        assertEquals(0, proxyPort("NeedsLogin", signedIn = false, port = 4000))
    }
}
