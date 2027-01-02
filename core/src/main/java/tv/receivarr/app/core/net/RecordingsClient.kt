package tv.receivarr.app.core.net

import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStorage
import tv.receivarr.app.core.model.SeriesRule

/**
 * Dispatcharr's DVR as the signed-in viewer, either through the companion ([CompanionRecordingsApi]) or
 * straight from Dispatcharr ([DispatcharrRecordingsApi], Dispatcharr mode). Refusals throw
 * [RecordingRefused] with a sentence to show.
 */
interface RecordingsClient {
    suspend fun list(): List<Recording>
    /** The recordings storage, shared by every viewer; null when the server can't tell. */
    suspend fun storage(): RecordingStorage?
    suspend fun series(): List<SeriesRule>
    /** Records [channelId] from [from] (default: the programme's start) to [end]. */
    suspend fun schedule(channelId: String, start: Long, end: Long, title: String, description: String, from: Long? = null)
    /** Every episode: this exact title on this channel, now and in future. */
    suspend fun everyEpisode(channelId: String, title: String)
    suspend fun stopSeries(rule: SeriesRule)
    suspend fun stop(id: Int)
    suspend fun delete(id: Int)
    /** The original file, played directly (seeking by byte ranges). */
    fun fileUrl(id: Int): String
    /** For [Http.authorise]: the token for this server's recording files; null for any other address. Never part of the address. */
    fun tokenFor(url: String): String?
}

/** The server said no; [code] 401 means the session is gone (e.g. the companion restarted). */
class RecordingRefused(message: String, val code: Int = 0) : Exception(message)

/** Turns a server's refusal ({"error": "..."} or Dispatcharr's {"detail": "..."}) into [RecordingRefused]. */
suspend fun <T> refusing(block: suspend () -> T): T = try {
    block()
} catch (e: HttpException) {
    val msg = runCatching { json.parseToJsonElement(e.body).obj()?.let { it.str("error") ?: it.str("detail") } }.getOrNull()
    throw RecordingRefused(msg ?: "HTTP ${e.code}", e.code)
}

/** Which series rule to remove, as both servers name it. */
fun SeriesRule.query(): String = buildString {
    append("tvg_id=").append(tvgId.urlEncoded()).append("&title=").append(title.urlEncoded())
    epgSourceId?.let { append("&epg_source_id=").append(it.urlEncoded()) }
}
