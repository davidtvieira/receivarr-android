package tv.receivarr.app.core.net

import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Dns
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Once Tailscale is to be used, nothing for home gets there any other way. */
@RunWith(RobolectricTestRunner::class)
class StrictRouteTest {
    /** A home server that can be reached directly: a tailnet name that resolves to this machine. */
    private val home = MockWebServer().apply { start() }
    private val client = Http.client.newBuilder().dns(object : Dns {
        override fun lookup(hostname: String) = listOf(InetAddress.getByAddress(hostname, byteArrayOf(127, 0, 0, 1)))
    }).build()
    private val url get() = "http://iptv.ts.net:${home.port}/"

    private fun get() = client.newCall(Request.Builder().url(url).build()).execute()

    private fun required() {
        Http.via = LocalProxy("app") { LocalProxy.BLOCKED to "x" }
    }

    @After fun close() {
        Http.via = null
        Http.client.connectionPool.evictAll()
        home.close()
    }

    @Test fun `not connected, a request fails and nothing is sent`() {
        required()
        assertThrows(IOException::class.java) { get() }
        assertEquals(0, home.requestCount)
    }

    @Test fun `a direct connection left open is not used again`() {
        home.enqueue(MockResponse(body = "one"))
        home.enqueue(MockResponse(body = "two"))
        get().use { assertEquals("one", it.body.string()) }
        required()
        assertThrows(IOException::class.java) { get() }
        assertEquals(1, home.requestCount)
    }

    @Test fun `a stream already running directly is cut`() {
        home.enqueue(MockResponse.Builder().body("x".repeat(100_000)).throttleBody(1_000, 100, TimeUnit.MILLISECONDS).build())
        get().use { res ->
            val body = res.body.source()
            body.require(1_000)
            Http.dropDirect()
            assertThrows(IOException::class.java) { body.readByteArray() }
        }
    }
}
