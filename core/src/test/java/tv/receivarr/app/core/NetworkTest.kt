package tv.receivarr.app.core

import tv.receivarr.app.core.ui.daysLeft
import tv.receivarr.app.core.util.DAY_MS
import tv.receivarr.app.core.util.HOUR_MS
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.model.SeriesRule
import tv.receivarr.companion.CompanionApi
import tv.receivarr.app.core.companion.SessionResult
import tv.receivarr.companion.CompanionRecordingsApi
import tv.receivarr.app.core.net.DispatcharrAccountApi
import tv.receivarr.app.core.net.DispatcharrApi
import tv.receivarr.app.core.net.DispatcharrRecordingsApi
import tv.receivarr.app.core.net.DispatcharrSession
import tv.receivarr.app.core.net.LoginError
import tv.receivarr.app.core.net.RecordingRefused
import tv.receivarr.app.core.net.XmltvParser
import tv.receivarr.app.support.FakeServer

/** What the app sends to Dispatcharr and the companion, and how it reads the answers. */
@RunWith(RobolectricTestRunner::class)
class NetworkTest {
    private val server = FakeServer()
    private val login = Credentials("ana", "secret")
    private val dispatcharr = DispatcharrApi(server.url)
    private val companion = CompanionApi(server.url)

    @After fun close() = server.close()

    @Test fun `signing in reads the account and tells the refusals apart`(): Unit = runBlocking {
        assertEquals(2, dispatcharr.login(login).maxConnections)
        assertThrows(LoginError.WrongLogin::class.java) { runBlocking { dispatcharr.login(login.copy(password = "no")) } }
        server.failOnce["/player_api.php"] = 403
        assertThrows(LoginError.Forbidden::class.java) { runBlocking { dispatcharr.login(login) } }
        server.failOnce["/player_api.php"] = 500
        assertThrows("a failing server is not a wrong password", LoginError.Unreachable::class.java) { runBlocking { dispatcharr.login(login) } }
        server.accountStatus = "Banned"
        assertThrows(LoginError.Inactive::class.java) { runBlocking { dispatcharr.login(login) } }
    }

    @Test fun `channels come in number order with catch-up days and logos on the server's address`(): Unit = runBlocking {
        val channels = dispatcharr.channels(login)
        assertEquals(listOf("1", "2", "3"), channels.map { it.id })
        assertEquals(2, channels[0].archiveDays)
        assertEquals(0, channels[1].archiveDays)
        assertEquals("${server.url}/api/channels/logos/4/cache/", channels[0].icon)
        assertEquals("another site's logo is not asked for", null, channels[2].icon)
        assertEquals(listOf("Sports", "News"), dispatcharr.groups(login).map { it.name })
    }

    @Test fun `the guide keeps what falls in the window`(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        val all = dispatcharr.guide(login, (now - 86_400_000)..(now + 86_400_000))
        assertEquals(listOf("Yesterday's Derby", "Live Derby", "Match Analysis"), all.getValue("sport.pt").map { it.title })
        val p = all.getValue("sport.pt")[1]
        assertEquals("About Live Derby", p.description)
        assertEquals(listOf("Football"), p.categories)
        assertEquals("S1E2", p.episode)
        val later = dispatcharr.guide(login, now..(now + 1))
        assertEquals(listOf("Live Derby"), later.getValue("sport.pt").map { it.title })
    }

    @Test fun `guide times need a start and an end`() {
        assertEquals(0L, XmltvParser.parseTime("19700101000000 +0000"))
        assertEquals(0L, XmltvParser.parseTime("19700101000000"))
        assertEquals(0L, XmltvParser.parseTime("19700101010000 +0100"))
        assertNull(XmltvParser.parseTime("tomorrow"))
        assertNull(XmltvParser.parseTime(null))
    }

    @Test fun `stream addresses escape the login`() {
        val odd = Credentials("a b", "p/q?#")
        assertEquals("${server.url}/live/a%20b/p%2Fq%3F%23/7.ts", dispatcharr.liveUrl(odd, "7"))
        assertEquals("${server.url}/live/a%20b/p%2Fq%3F%23/7.m3u8", dispatcharr.liveUrl(odd, "7", hls = true))
        assertEquals("${server.url}/timeshift/ana/secret/30/2026-01-02:03-04/7.ts", dispatcharr.timeshiftUrl(login, "7", "2026-01-02:03-04", 30))
    }

    @Test fun `the companion gives its settings, a session and the source's details`(): Unit = runBlocking {
        assertTrue(companion.config().recordings)
        assertEquals("0.35.2", companion.about()?.dispatcharr)
        val ok = companion.session(login) as SessionResult.Ok
        assertEquals(DvrAccess.MANAGE, ok.session.dvr)
        assertEquals("Ana Silva", ok.session.account?.name)
        assertEquals(1, ok.session.account?.providers?.size)
        assertEquals(SessionResult.Failed, companion.session(login.copy(password = "no")))
        assertNull("an unreachable server", CompanionApi("http://127.0.0.1:1").about())
    }

    @Test fun `without the companion the account comes from Dispatcharr, providers unnamed`(): Unit = runBlocking {
        val (session, ip) = DispatcharrAccountApi(DispatcharrSession(server.url, login)).info()
        assertEquals("Ana Silva", session.account?.name)
        assertEquals(DvrAccess.MANAGE, session.dvr)
        assertEquals("only providers behind the viewer's channels", listOf("Provider 1"), session.account?.providers?.map { it.name })
        assertEquals("203.0.113.9", ip?.ip)
    }

    @Test fun `recording access follows Dispatcharr's levels`(): Unit = runBlocking {
        suspend fun dvr(level: Int, set: String? = null): DvrAccess {
            server.userLevel = level
            server.dvrAccess = set
            return DispatcharrSession(server.url, login).me().dvr
        }
        assertEquals(DvrAccess.NONE, dvr(0, "manage"))
        assertEquals(DvrAccess.VIEW, dvr(1))
        assertEquals(DvrAccess.MANAGE, dvr(1, "manage"))
        assertEquals(DvrAccess.NONE, dvr(1, "none"))
        assertEquals(DvrAccess.MANAGE, dvr(10))
    }

    @Test fun `of several pictures the guide's first is shown`() {
        val guide = """<tv><programme channel="1" start="19700101000000 +0000" stop="19700101010000 +0000"><title>A</title>
            <icon src=""/><icon src=" http://p/1.jpg "/><icon src="http://p/2.jpg"/></programme></tv>"""
        assertEquals("http://p/1.jpg", XmltvParser.parse(guide.byteInputStream(), 0L..HOUR_MS).getValue("1").single().image)
    }

    @Test fun `a subscription's days are whole ones, and an ended one is below none`() {
        assertEquals(listOf(-1, 0, 0, 1), listOf(-1L, 1L, DAY_MS - 1, DAY_MS).map { daysLeft(it, now = 0) })
    }

    @Test fun `an expired token is renewed without the password`(): Unit = runBlocking {
        val session = DispatcharrSession(server.url, login)
        session.user()
        server.failOnce["/api/accounts/users/me/"] = 401
        session.user()
        assertEquals(1, server.asked("POST", "/api/accounts/token/").size)
        assertEquals(1, server.asked("POST", "/api/accounts/token/refresh/").size)
        assertEquals("Bearer renewed-token", server.asked("GET", "/api/accounts/users/me/").last().auth)
        // The viewer asking is about the password itself.
        session.askAgain()
        session.user()
        assertEquals(2, server.asked("POST", "/api/accounts/token/").size)
    }

    @Test fun `Dispatcharr's recordings are read and made as the viewer`(): Unit = runBlocking {
        server.recordings = """[{"id":1,"channel":1,"start_time":"2020-01-01T10:00:00Z","end_time":"2020-01-01T11:00:00Z",
            "custom_properties":{"status":"recording","started_by":"ana","program":{"title":"Old"}}},
            {"id":2,"channel":1,"start_time":"2099-01-01T10:00:00Z","end_time":"2099-01-01T11:00:00Z","custom_properties":{}}]"""
        val api = DispatcharrRecordingsApi(DispatcharrSession(server.url, login))
        val (later, old) = api.list()
        assertEquals("newest first", 2, later.id)
        assertEquals("SCHEDULED", later.status.name)
        assertEquals("still recording long after its end", "INTERRUPTED", old.status.name)
        assertTrue(old.mine)
        assertNull("no storage figure without the companion", api.storage())

        val start = System.currentTimeMillis() + 3_600_000
        api.schedule("1", start, start + 3_600_000, "Derby", "")
        assertTrue(server.asked("POST", "/api/channels/recordings/").single().body.contains("\"started_by\":\"ana\""))
        api.everyEpisode("1", "Derby")
        assertTrue(server.asked("POST", "/api/channels/series-rules/").single().body.contains("\"tvg_id\":\"sport.pt\""))
        api.stopSeries(SeriesRule("A & B", "1", "sport.pt", "3"))
        assertEquals("tvg_id=sport.pt&title=A+%26+B&epg_source_id=3", server.asked("DELETE", "/api/channels/series-rules/").single().query)
        api.stop(1)
        api.delete(1)
        assertEquals("Bearer dispatcharr-token", server.asked("DELETE", "/api/channels/recordings/1/").single().auth)
        assertNotNull(api.tokenFor(api.fileUrl(1)))
        assertNull("the token never goes elsewhere", api.tokenFor("https://example.com/file"))
    }

    @Test fun `view-only accounts cannot change recordings`(): Unit = runBlocking {
        server.userLevel = 1
        val api = DispatcharrRecordingsApi(DispatcharrSession(server.url, login))
        for (change in listOf<suspend () -> Unit>({ api.delete(1) }, { api.stop(1) }, { api.everyEpisode("1", "x") })) {
            val refused = assertThrows(RecordingRefused::class.java) { runBlocking { change() } }
            assertEquals(403, refused.code)
        }
        assertTrue(server.asked("DELETE", "/api/channels/recordings/1/").isEmpty())
    }

    @Test fun `the companion's recordings carry the session token and its refusals`(): Unit = runBlocking {
        server.companionRecordings = """[{"id":3,"channelId":"1","title":"Derby","start":1,"end":2,"status":"completed","file":true,"mine":true,
            "actual":{"from":1,"to":2,"bytes":42}}]"""
        val api = CompanionRecordingsApi(server.url) { "tok en" }
        assertEquals(42L, api.list().single().bytes)
        assertEquals(10L, api.storage()?.limit)
        assertEquals("the token is no part of the address", "${server.url}/rec/3/file", api.fileUrl(3))
        assertEquals("tok en", api.tokenFor(api.fileUrl(3)))
        for (other in listOf("https://example.com/rec/3/file", "${server.url}/thumbnail", "${server.url}.example.com/rec/3/file")) assertNull(other, api.tokenFor(other))
        assertEquals("tok", CompanionRecordingsApi("http://Home.example:80") { "tok" }.tokenFor("http://home.example/rec/3/file"))
        api.schedule("1", 10, 20, "Derby", "d", from = 15)
        assertTrue(server.asked("POST", "/rec/schedule").single().body.contains("\"from\":15"))
        server.failOnce["/rec/3"] = 409
        val refused = assertThrows(RecordingRefused::class.java) { runBlocking { api.delete(3) } }
        assertEquals(409, refused.code)
        assertEquals("no", refused.message)
    }

    @Test fun `Dispatcharr gives the source's details and the public IP itself`(): Unit = runBlocking {
        val api = DispatcharrAccountApi(DispatcharrSession(server.url, login))
        val info = api.streamInfo("1")!!
        assertEquals(1080, info.height)
        assertEquals(50.0, info.fps, 0.0)
        assertEquals(4400, info.kbps)
        assertEquals("PT", api.info().second?.country)
        assertTrue("nothing asked of a companion", server.requests.none { it.path == "/ip.json" || it.path == "/stream-info" })
    }
}
