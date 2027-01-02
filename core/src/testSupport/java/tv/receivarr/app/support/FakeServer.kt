package tv.receivarr.app.support

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import tv.receivarr.app.core.net.json
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.CopyOnWriteArrayList
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest

/**
 * A Dispatcharr and a companion server in one (their paths don't overlap), with just enough
 * behaviour for the app to run against it. Change the fields to set a case up; [requests]
 * records what was asked.
 */
class FakeServer : AutoCloseable {
    var version = "0.35.2"
    /** The XC password, and Dispatcharr's own (null: the same). */
    var password = "secret"
    var ownPassword: String? = null
    var accountStatus = "Active"
    var maxConnections = 2
    var activeConnections = 0
    /** Dispatcharr's user record. */
    var userLevel = 10
    var dvrAccess: String? = null
    var streamLimit = 0
    var catchupEnabled = true
    /** Companion switches. */
    var recordingsOn = true
    var sessionDvr = "manage"
    /** GitHub's answer for the latest release. */
    var release = "{}"
    /** Receivarr Dev's release; null: none just now. */
    var devRelease: String? = null
    /** Makes the next request to a path starting with the key answer with this status. */
    val failOnce = mutableMapOf<String, Int>()
    /** Requests to paths starting with this get no answer until it is null again. */
    @Volatile var holding: String? = null
    var profile = """{"favs":[],"favCats":[]}"""
    var recordings = "[]"
    var companionRecordings = "[]"
    var seriesRules = """{"rules":[]}"""

    val requests = CopyOnWriteArrayList<Request>()
    data class Request(val method: String, val path: String, val query: String, val body: String, val auth: String?)

    private val server = MockWebServer()
    val url: String
    private val now = System.currentTimeMillis()

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val r = Request(
                    request.method, request.url.encodedPath, request.url.encodedQuery.orEmpty(),
                    request.body?.utf8().orEmpty(), request.headers["Authorization"],
                )
                requests += r
                while (holding?.let { r.path.startsWith(it) } == true) Thread.sleep(10)
                failOnce.keys.firstOrNull { r.path.startsWith(it) }?.let { return reply(failOnce.remove(it)!!, """{"detail":"no"}""") }
                return answer(r, request.url.queryParameter("username"), request.url.queryParameter("password"), request.url.queryParameter("action"))
            }
        }
        server.start()
        url = server.url("/").toString().trimEnd('/')
    }

    fun asked(method: String, path: String) = requests.filter { it.method == method && it.path == path }

    private fun reply(code: Int, body: String) = MockResponse(code = code, body = body)
    private fun ok(body: String) = reply(200, body)

    private fun answer(r: Request, user: String?, pass: String?, action: String?): MockResponse = when {
        r.path == "/api/core/version/" -> ok("""{"version":"$version"}""")
        r.path == "/about.json" -> ok("""{"dispatcharr":"$version","supported":"0.35.x"}""")
        r.path == "/config.json" -> ok(
            """{"epg":{"ttlHours":2},"recordings":$recordingsOn,"catchup":true,
               "player":{"rewindHours":6,"startBufferMs":500},"guide":{"pastHours":12,"futureHours":24}}""",
        )
        r.path == "/player_api.php" -> when {
            pass != password -> reply(401, "")
            action == "get_live_categories" -> ok("""[{"category_id":"1","category_name":"Sports"},{"category_id":"2","category_name":"News"}]""")
            action == "get_live_streams" -> ok(channels())
            else -> ok("""{"user_info":{"auth":1,"status":"$accountStatus","max_connections":"$maxConnections","active_cons":"$activeConnections"}}""")
        }
        r.path == "/xmltv.php" -> ok(xmltv())
        r.path == "/api/accounts/token/" && "\"password\":\"${ownPassword ?: password}\"" !in r.body -> reply(401, """{"detail":"No active account"}""")
        r.path == "/api/accounts/token/" -> ok("""{"access":"dispatcharr-token","refresh":"refresh"}""")
        r.path == "/api/accounts/token/refresh/" -> ok("""{"access":"renewed-token"}""")
        r.path == "/api/accounts/users/me/" -> ok(
            """{"username":"ana","first_name":"Ana","last_name":"Silva","email":"ana@example.com","user_level":$userLevel,
               "stream_limit":$streamLimit,"custom_properties":{"dvr_access":${dvrAccess?.let { "\"$it\"" }},"catchup_enabled":$catchupEnabled}}""",
        )
        r.path == "/api/m3u/accounts/" -> ok(
            """[{"id":7,"name":"Secret Provider","is_active":true,"profiles":[{"is_active":true,"exp_date":"2027-06-01T00:00:00Z","max_streams":2}]},
                {"id":8,"name":"Unused","is_active":true,"profiles":[{"is_active":true,"exp_date":"2027-01-01T00:00:00Z","max_streams":1}]}]""",
        )
        r.path == "/api/core/settings/env/" -> ok("""{"public_ip":"203.0.113.9","country_code":"PT","city":"Lisbon"}""")
        r.path == "/api/channels/channels/" -> ok("""[{"id":1,"streams":[{"m3u_account":7}]},{"id":2,"streams":[]}]""")
        r.path == "/api/channels/channels/1/" -> ok("""{"id":1,"epg_data_id":5}""")
        r.path == "/api/channels/channels/1/streams/stats/" -> ok(
            """[{"id":10,"stream_stats_updated_at":"2026-01-01T00:00:00Z","stream_stats":{"width":1920,"height":1080,"source_fps":50,
               "video_codec":"h264","audio_codec":"aac","audio_channels":"stereo","video_bitrate":4000,"audio_bitrate":400}}]""",
        )
        r.path == "/api/epg/epgdata/5/" -> ok("""{"tvg_id":"sport.pt","epg_source":3}""")
        r.path == "/api/channels/recordings/" -> if (r.method == "GET") ok(recordings) else ok("""{"id":99}""")
        r.path.startsWith("/api/channels/recordings/") -> ok("{}")
        r.path == "/api/channels/series-rules/" -> ok(if (r.method == "GET") seriesRules else "{}")

        r.path == "/session" -> if (r.body.contains("\"p\":\"$password\"")) {
            ok(
                """{"token":"session-token","level":$userLevel,"dvr":"$sessionDvr","account":{"name":"Ana Silva","email":"ana@example.com",
                   "streamLimit":$streamLimit,"catchup":$catchupEnabled,"providers":[{"name":"Provider 1","expires":"2027-06-01T00:00:00Z","streams":2}]}}""",
            )
        } else {
            ok("""{"token":null}""")
        }
        r.path == "/refresh" -> ok("{}")
        r.path == "/profile" -> {
            val said = json.parseToJsonElement(r.body) as JsonObject
            val kept = (json.parseToJsonElement(profile) as JsonObject) + (said["set"] as? JsonObject).orEmpty()
            val added = (said["add"] as? JsonObject).orEmpty().mapValues { (k, v) -> JsonArray(((v as JsonArray) + (kept[k] as? JsonArray).orEmpty()).distinct()) }
            profile = JsonObject(kept + added).toString()
            ok("""{"profile":$profile}""")
        }
        r.path == "/rec/list" -> ok(companionRecordings)
        r.path == "/rec/storage" -> ok("""{"used":5,"limit":10}""")
        r.path == "/rec/series" -> ok(if (r.method == "GET") "[]" else """{"ok":true}""")
        r.path.startsWith("/rec/") -> ok("""{"ok":true}""")
        r.path.endsWith("/releases/latest") -> ok(release)
        r.path.endsWith("/releases/tags/dev") -> devRelease?.let(::ok) ?: reply(404, "")
        r.path.startsWith("/download/") -> ok("APK")
        else -> reply(404, "")
    }

    private fun channels() = """[
        {"stream_id":2,"name":"News 24","num":2,"category_id":"2","epg_channel_id":"news.pt","tv_archive":0},
        {"stream_id":1,"name":"Sport TV 1","num":1,"category_id":"1","epg_channel_id":"sport.pt","tv_archive":1,"tv_archive_duration":2,
         "stream_icon":"http://10.0.0.1:9191/api/channels/logos/4/cache/"},
        {"stream_id":3,"name":"Música","num":3,"category_id":"2","epg_channel_id":"music.pt","stream_icon":"https://cdn.example.com/m.png"}
    ]"""

    /** Sport: an earlier match, one on now and one next. News: a bulletin on now. Music: nothing on. */
    private fun xmltv(): String {
        val f = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z").withZone(ZoneOffset.UTC)
        val min = 60_000L
        fun prog(ch: String, from: Long, to: Long, title: String, category: String) =
            """<programme channel="$ch" start="${f.format(Instant.ofEpochMilli(now + from * min))}" stop="${f.format(Instant.ofEpochMilli(now + to * min))}">
               <title>$title</title><desc>About $title</desc><category>$category</category><episode-num>S1E2</episode-num></programme>"""
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><tv>" +
            prog("sport.pt", -120, -30, "Yesterday's Derby", "Football") +
            prog("sport.pt", -30, 60, "Live Derby", "Football") +
            prog("sport.pt", 60, 120, "Match Analysis", "Talk") +
            prog("news.pt", -10, 50, "Evening News", "News") +
            "</tv>"
    }

    override fun close() = server.close()
}
