package tv.receivarr.app.core.net

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What goes through the proxy inside the app (the phone's Tailscale extra), and with what. */
@RunWith(RobolectricTestRunner::class)
class LocalProxyTest {
    /** Stands in for the proxy: it sees what the app sends it. */
    private val proxy = MockWebServer().apply { start() }
    private val basic = "Basic YXBwOng=" // app:x

    private fun use(port: Int = proxy.port) {
        Http.via = LocalProxy("app") { port to "x" }
    }

    @After fun close() {
        Http.via = null
        Http.client.connectionPool.evictAll()
        proxy.close()
    }

    private fun get(url: String) = Http.client.newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }

    @Test fun `home and tailnet addresses are told from the internet's`() {
        listOf("192.168.1.2", "10.0.0.5", "172.16.0.1", "172.31.255.1", "100.64.0.1", "100.127.0.1", "fd7a:115c:a1e0::1", "iptv", "iptv.tail0example.ts.net", "server.lan")
            .forEach { assertTrue(it, isHomeHost(it)) }
        listOf("8.8.8.8", "172.32.0.1", "100.128.0.1", "example.com", "api.github.com", "localhost", "127.0.0.1", "2001:db8::1", "ts.net.example.com")
            .forEach { assertFalse(it, isHomeHost(it)) }
    }

    @Test fun `a home address goes to the proxy, with its password`() {
        use()
        proxy.enqueue(MockResponse(body = "through"))
        assertEquals("through", get("http://192.168.1.2:9191/api/core/version/"))
        val asked = proxy.takeRequest()
        assertEquals("GET http://192.168.1.2:9191/api/core/version/ HTTP/1.1", asked.requestLine)
        assertEquals(basic, asked.headers["Proxy-Authorization"])
    }

    @Test fun `https asks the proxy for a pipe, with its password`() {
        use()
        proxy.enqueue(MockResponse(code = 502))
        runCatching { get("https://iptv.tail0example.ts.net/") }
        val asked = proxy.takeRequest()
        assertEquals("CONNECT iptv.tail0example.ts.net:443 HTTP/1.1", asked.requestLine)
        assertEquals(basic, asked.headers["Proxy-Authorization"])
    }

    @Test fun `what is not at home goes straight, and never sees the password`() {
        val elsewhere = MockWebServer().apply { start(); enqueue(MockResponse(body = "direct")) }
        use()
        assertEquals("direct", get(elsewhere.url("/").toString()))
        assertNull(elsewhere.takeRequest().headers["Proxy-Authorization"])
        assertEquals(0, proxy.requestCount)
        elsewhere.close()
    }

    @Test fun `while Tailscale is not connected nothing is sent to the proxy`() {
        use(port = 0)
        val route = Http.client.proxySelector.select(java.net.URI("http://192.168.1.2/"))
        assertEquals(listOf(java.net.Proxy.NO_PROXY), route)
    }
}
