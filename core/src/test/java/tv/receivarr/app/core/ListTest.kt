package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.receivarr.app.core.data.Source
import tv.receivarr.app.core.net.parseM3u
import tv.receivarr.app.core.screen.SetupState
import tv.receivarr.app.core.screen.listOf

/** Simple mode: what the fields add, and how a playlist is read. */
class ListTest {

    @Test fun `a channel keeps its id when the list changes order, also when two addresses clash`() {
        // These two come to the same short number.
        val urls = listOf("http://x/20356", "http://x/20879", "http://x/1")
        fun ids(order: List<String>) = parseM3u("#EXTM3U\n" + order.joinToString("\n") { "#EXTINF:-1,A\n$it" }).entries.associate { it.url to it.id }
        val ids = ids(urls)
        assertEquals(3, ids.values.distinct().size)
        assertEquals(ids, ids(urls.reversed()))
    }

    @Test fun `a playlist gives its channels, groups, numbers and guide`() {
        val list = parseM3u(
            """
            #EXTM3U url-tvg="http://p/guide.xml"
            #EXTINF:-1 tvg-id="one.pt" tvg-logo="http://p/1.png" tvg-chno="5" group-title="News",One
            http://p/1.ts
            #EXTINF:-1,Two, the second
            http://p/2.ts
            """.trimIndent(),
        )
        assertEquals("http://p/guide.xml", list.guide)
        assertEquals(listOf("One", "Two, the second"), list.entries.map { it.name })
        assertEquals(listOf(5, 2), list.entries.map { it.num })
        assertEquals(listOf("News", "Channels"), list.entries.map { it.group })
        assertEquals("one.pt", list.entries[0].tvgId)
        assertEquals(2, list.entries.map { it.id }.distinct().size)
    }

    @Test fun `a provider login is added as it is, and a get_php link as the same`() {
        val (servers, login) = listOf(SetupState(simple = true, server = "p.example:8080/", username = "ana", password = "secret"))!!
        assertEquals(Source.XTREAM, servers.source)
        assertEquals("http://p.example:8080", servers.dispatcharr)
        assertEquals("ana", login.username)
        val link = SetupState(simple = true, link = true, playlist = "http://p.example:8080/get.php?username=ana&password=secret&type=m3u_plus")
        assertEquals(servers to login, listOf(link))
    }

    @Test fun `any other link stays a playlist, with its guide`() {
        val (servers, login) = listOf(SetupState(simple = true, link = true, playlist = "https://p.example/tv.m3u", guide = "https://p.example/g.xml"))!!
        assertEquals(Source.M3U, servers.source)
        assertEquals("https://p.example/g.xml", servers.guide)
        assertEquals("p.example", login.username)
        assertNull(listOf(SetupState(simple = true, link = true, playlist = "not an address")))
    }
}
