package tv.receivarr.app.core.net

import java.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.model.RecordingStorage
import tv.receivarr.app.core.model.SeriesRule
import tv.receivarr.app.core.util.MINUTE_MS
import tv.receivarr.app.core.util.isoMillis

/**
 * Dispatcharr's recordings straight from Dispatcharr's own API (Dispatcharr mode, no companion).
 * Shows every recording Dispatcharr gives this login: no per-user filter and no cap of its own
 * (those are the companion's), only Dispatcharr's rules. Storage isn't available in this mode
 * (only the companion measures the recordings folder).
 */
class DispatcharrRecordingsApi(private val dispatcharr: DispatcharrSession) : RecordingsClient {

    override suspend fun list(): List<Recording> = refusing {
        dispatcharr.rows("/api/channels/recordings/")
            .map(::shape)
            .sortedByDescending { it.start }
    }

    /** Not available in Dispatcharr mode. */
    override suspend fun storage(): RecordingStorage? = null

    override suspend fun series(): List<SeriesRule> = refusing {
        val rules = dispatcharr.get("/api/channels/series-rules/").obj()?.get("rules").objects()
        val mine = dispatcharr.rows("/api/channels/channels/?page_size=10000").map { it.int("id") }.toSet()
        rules
            .filter { r -> r.int("channel_id").let { it == 0 || it in mine } }
            .map { r ->
                SeriesRule(
                    r.str("title") ?: r.str("description").orEmpty(),
                    r.int("channel_id").takeIf { it != 0 }?.toString().orEmpty(),
                    r.str("tvg_id").orEmpty(),
                    r.str("epg_source_id"),
                )
            }
    }

    override suspend fun schedule(channelId: String, start: Long, end: Long, title: String, description: String, from: Long?): Unit = refusing {
        requireManage("Your account can watch recordings but not make them")
        val ch = channelId.toIntOrNull() ?: throw RecordingRefused("Bad programme", 400)
        if (end <= start || end < System.currentTimeMillis()) throw RecordingRefused("Bad programme", 400)
        val begin = from?.takeIf { it in (start + 1) until end } ?: start
        dispatcharr.authed {
            Http.postJson("${dispatcharr.baseUrl}/api/channels/recordings/", buildJsonObject {
                put("channel", ch)
                put("start_time", iso(begin))
                put("end_time", iso(end))
                putJsonObject("custom_properties") {
                    put("started_by", dispatcharr.username)
                    putJsonObject("program") {
                        put("title", title.take(300))
                        put("description", description.take(4000))
                        put("start_time", iso(start))
                        put("end_time", iso(end))
                    }
                }
            }, it)
        }
    }

    override suspend fun everyEpisode(channelId: String, title: String): Unit = refusing {
        requireManage()
        val t = title.trim().take(300)
        val ch = channelId.toIntOrNull() ?: throw RecordingRefused("Bad programme", 400)
        if (t.isEmpty()) throw RecordingRefused("Bad programme", 400)
        // The rule follows the channel's EPG id as Dispatcharr knows it.
        val channel = dispatcharr.get("/api/channels/channels/$ch/").obj()
        val epgId = channel?.int("epg_data_id") ?: 0
        val epg = (if (epgId != 0) dispatcharr.get("/api/epg/epgdata/$epgId/").obj() else null)
            ?: throw RecordingRefused("This channel has no guide data to follow", 400)
        val tvg = epg.str("tvg_id") ?: throw RecordingRefused("This channel has no guide data to follow", 400)
        val source = epg.int("epg_source")
        dispatcharr.authed {
            Http.postJson("${dispatcharr.baseUrl}/api/channels/series-rules/", buildJsonObject {
                put("title", t)
                put("title_mode", "exact")
                put("mode", "all")
                put("channel_id", ch)
                put("tvg_id", tvg)
                if (source != 0) put("epg_source_id", source)
            }, it)
        }
    }

    override suspend fun stopSeries(rule: SeriesRule): Unit = refusing {
        requireManage()
        dispatcharr.authed { Http.send("${dispatcharr.baseUrl}/api/channels/series-rules/?${rule.query()}", it, delete = true) }
    }

    override suspend fun stop(id: Int): Unit = refusing {
        requireManage()
        dispatcharr.authed { Http.postJson("${dispatcharr.baseUrl}/api/channels/recordings/$id/stop/", JsonObject(emptyMap()), it) }
    }

    override suspend fun delete(id: Int): Unit = refusing {
        requireManage()
        dispatcharr.authed { Http.send("${dispatcharr.baseUrl}/api/channels/recordings/$id/", it, delete = true) }
    }

    /** Dispatcharr's file; the player's requests to it get this viewer's token (see [Http.authorise]). */
    override fun fileUrl(id: Int) = "${dispatcharr.baseUrl}/api/channels/recordings/$id/file/"

    /** For [Http.authorise]: the token for this server's recording files, signing in when needed. */
    override fun tokenFor(url: String): String? {
        if (!url.startsWith("${dispatcharr.baseUrl}/api/channels/recordings/")) return null
        return runCatching { runBlocking { dispatcharr.token() } }.getOrNull()
    }

    private suspend fun requireManage(message: String = "Not allowed") {
        if (dispatcharr.me().dvr != DvrAccess.MANAGE) throw RecordingRefused(message, 403)
    }

    // --- Shaping, as the companion does -----------------------------------------------------------

    private fun shape(r: JsonObject): Recording {
        val cp = r.child("custom_properties")
        val prog = cp?.child("program")
        val start = time(r.str("start_time"))
        val end = time(r.str("end_time"))
        val now = System.currentTimeMillis()
        var status = cp?.str("status").orEmpty()
        if (status.isEmpty()) status = when {
            start == 0L || end == 0L -> "unknown" // dates that can't be read say nothing
            end <= now -> "completed"
            start <= now -> "recording"
            else -> "scheduled"
        }
        // Still "recording" long after its end: it died.
        if (status == "recording" && end > 0 && end + 30 * MINUTE_MS < now) status = "interrupted"
        val from = time(cp?.str("started_at"))
        val to = time(cp?.str("stopped_at") ?: cp?.str("ended_at"))
        val actual = from > 0 && to > from
        val by = cp?.str("started_by")
        return Recording(
            id = r.int("id"),
            channelId = r.int("channel").toString(),
            title = prog?.str("title") ?: cp?.str("file_name") ?: "Recording",
            description = prog?.str("description") ?: cp?.str("description").orEmpty(),
            start = start,
            end = end,
            status = RecordingStatus.from(status),
            actualFrom = from.takeIf { actual },
            actualTo = to.takeIf { actual },
            bytes = if (actual) cp?.long("bytes_written") ?: 0L else 0L,
            hasFile = !cp?.str("file_path").isNullOrBlank() && status in setOf("completed", "stopped", "interrupted"),
            mine = by == dispatcharr.username,
            startedBy = by?.takeIf { it.isNotBlank() },
        )
    }

    /** 0 when Dispatcharr gives none; its started_at / stopped_at come without a zone and are UTC. */
    private fun time(v: String?): Long = isoMillis(v) ?: 0

    private fun iso(t: Long) = Instant.ofEpochMilli(t).toString()
}
