package tv.receivarr.companion

import tv.receivarr.app.core.net.query
import tv.receivarr.app.core.net.Http
import tv.receivarr.app.core.net.RecordingsClient
import tv.receivarr.app.core.net.RecordingRefused
import tv.receivarr.app.core.net.refusing
import tv.receivarr.app.core.net.obj
import tv.receivarr.app.core.net.objects
import tv.receivarr.app.core.net.str
import tv.receivarr.app.core.net.int
import tv.receivarr.app.core.net.long
import tv.receivarr.app.core.net.bool
import tv.receivarr.app.core.net.child
import tv.receivarr.app.core.net.json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.model.RecordingStorage
import tv.receivarr.app.core.model.SeriesRule

/**
 * The companion server's /rec/ routes: Dispatcharr's DVR as the signed-in viewer
 * ([token] from the session), so Dispatcharr's own permissions apply.
 * Refusals throw [RecordingRefused] with the server's sentence, to show as is.
 */
class CompanionRecordingsApi(private val baseUrl: String, private val token: () -> String?) : RecordingsClient {

    override suspend fun list(): List<Recording> = refusing {
        Http.getJson("$baseUrl/rec/list", token()).objects().map { o ->
            val actual = o.child("actual")
            Recording(
                id = o.int("id"),
                channelId = o.str("channelId").orEmpty(),
                title = o.str("title").orEmpty(),
                description = o.str("description").orEmpty(),
                start = o.long("start"),
                end = o.long("end"),
                status = RecordingStatus.from(o.str("status")),
                actualFrom = actual?.long("from"),
                actualTo = actual?.long("to"),
                bytes = actual?.long("bytes") ?: 0,
                hasFile = o.bool("file"),
                mine = o.bool("mine"),
                startedBy = o.str("startedBy")?.takeIf { it.isNotBlank() },
            )
        }
    }

    override suspend fun storage(): RecordingStorage? = runCatching {
        val o = Http.getJson("$baseUrl/rec/storage", token()).obj() ?: return@runCatching null
        if (o.str("used") == null) return@runCatching null
        RecordingStorage(o.long("used"), o.long("limit"))
    }.getOrNull()

    override suspend fun series(): List<SeriesRule> = refusing {
        Http.getJson("$baseUrl/rec/series", token()).objects().map { o ->
            SeriesRule(o.str("title").orEmpty(), o.str("channelId").orEmpty(), o.str("tvgId").orEmpty(), o.str("epgSourceId"))
        }
    }

    override suspend fun schedule(channelId: String, start: Long, end: Long, title: String, description: String, from: Long?): Unit = refusing {
        Http.postJson("$baseUrl/rec/schedule", buildJsonObject {
            put("channelId", channelId)
            put("start", start)
            put("end", end)
            from?.let { put("from", it) }
            put("title", title)
            put("description", description)
        }, token())
    }

    override suspend fun everyEpisode(channelId: String, title: String): Unit = refusing {
        Http.postJson("$baseUrl/rec/series", buildJsonObject {
            put("channelId", channelId)
            put("title", title)
        }, token())
    }

    override suspend fun stopSeries(rule: SeriesRule): Unit = refusing {
        Http.send("$baseUrl/rec/series?${rule.query()}", token(), delete = true)
    }

    override suspend fun stop(id: Int): Unit = refusing { Http.send("$baseUrl/rec/$id/stop", token()) }

    override suspend fun delete(id: Int): Unit = refusing { Http.send("$baseUrl/rec/$id", token(), delete = true) }

    override fun fileUrl(id: Int) = "$baseUrl/rec/$id/file"

    /** As OkHttp writes it: the host in small letters, without a port that goes without saying. */
    private val files = "$baseUrl/rec/".toHttpUrlOrNull()?.toString()

    override fun tokenFor(url: String): String? = if (files != null && url.startsWith(files)) token() else null
}
