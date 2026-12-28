package tv.receivarr.app.core.model

import kotlinx.serialization.Serializable
import tv.receivarr.app.core.util.DAY_MS

/** A live channel as the viewer's Xtream account sees it. */
@Serializable
data class Channel(
    val id: String,
    val name: String,
    val num: Int,
    /** Catch-up depth in days; 0 when the channel doesn't archive. */
    val archiveDays: Int,
    val groupId: String,
    val icon: String?,
    val epgId: String?,
) {
    val hasArchive get() = archiveDays > 0

    /** Catch-up still holds [programme] from its start. */
    fun canReplay(programme: Programme, now: Long) = hasArchive && now - programme.start < archiveDays * DAY_MS
}

@Serializable
data class Group(val id: String, val name: String)

/** One guide entry. Times are epoch milliseconds. */
@Serializable
data class Programme(
    val start: Long,
    val end: Long,
    val title: String,
    val description: String = "",
    val categories: List<String> = emptyList(),
    val episode: String? = null,
    val image: String? = null,
) {
    val durationMs get() = end - start
    fun isLive(now: Long) = now in start until end
    fun hasEnded(now: Long) = end <= now
    fun progress(now: Long) = ((now - start).toFloat() / durationMs).coerceIn(0f, 1f)
    fun minutesLeft(now: Long) = ((end - now + 59_999) / 60_000).toInt()
}

/** A programme together with the channel it airs on (one guide id can feed several channels). */
data class Airing(val channel: Channel, val programme: Programme)

/** Where a programme stands now; decides the pill and the actions. */
enum class AiringState { LIVE, UPCOMING, REPLAY, ENDED }

fun Airing.state(now: Long, catchup: Boolean): AiringState = when {
    programme.isLive(now) -> AiringState.LIVE
    programme.start > now -> AiringState.UPCOMING
    catchup && channel.canReplay(programme, now) -> AiringState.REPLAY
    else -> AiringState.ENDED
}

@Serializable
data class Credentials(val username: String, val password: String)

/** What the Xtream login tells us about the account. */
@Serializable
data class XtreamAccount(
    val status: String,
    val maxConnections: Int,
    val activeConnections: Int,
    /** When the provider's subscription ends (ms), when it says. */
    val expires: Long? = null,
)

enum class DvrAccess { NONE, VIEW, MANAGE }

/** Companion-server session: who the viewer is in Dispatcharr's terms. */
data class Session(
    val token: String,
    /** 0 streamer, 1 standard, 10 admin. */
    val level: Int,
    val dvr: DvrAccess,
    val account: Account? = null,
)

/** One IPTV provider subscription behind the viewer's channels ("Provider 1"…), soonest expiry first. */
data class Provider(val name: String, val expires: Long, val streams: Int)

/** Who the viewer is in Dispatcharr and what they may do (from the companion session). */
data class Account(
    /** Null when the viewer may not see them (streamers). */
    val providers: List<Provider>?,
    val name: String?,
    val email: String?,
    val streamLimit: Int,
    val catchup: Boolean,
    val movies: Boolean,
    val series: Boolean,
    val hideAdult: Boolean = false,
)

/** Settings read from the companion server, with defaults when there is none. */
@Serializable
data class ServerConfig(
    val epgTtlHours: Int = 2,
    val recordings: Boolean = false,
    val catchup: Boolean = true,
    val rewindHours: Int = 6,
    val startBufferMs: Int = 500,
    val guidePastHours: Int = 12,
    val guideFutureHours: Int = 24,
    /** Most recordings at once; 0 = no limit, -1 = as many as the viewer's stream limit. */
    val maxRecordings: Int = 0,
    /** The companion keeps the guide's pictures. */
    val thumbnails: Boolean = false,
)

/** The viewer's favourites; with a companion they are the same on every app. */
@Serializable
data class Profile(
    val favs: List<String> = emptyList(),
    val favCats: List<String> = emptyList(),
)

enum class RecordingStatus {
    SCHEDULED, RECORDING, COMPLETED, STOPPED, INTERRUPTED, FAILED, UNKNOWN;

    companion object {
        fun from(s: String?) = entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: FAILED
    }
}

/** One DVR recording; [actualFrom]/[actualTo] is what was really recorded (shorter when stopped). */
data class Recording(
    val id: Int,
    val channelId: String,
    val title: String,
    val description: String,
    val start: Long,
    val end: Long,
    val status: RecordingStatus,
    val actualFrom: Long?,
    val actualTo: Long?,
    val bytes: Long,
    val hasFile: Boolean,
    /** Started by this viewer (through the companion); false: another viewer's, a series rule's or made elsewhere. */
    val mine: Boolean = false,
    /** Who started it through the companion; null when nobody did (series rule, Dispatcharr, older ones). */
    val startedBy: String? = null,
)

/** Recordings storage, shared by every viewer: bytes used, and the most allowed (0 = no limit). */
data class RecordingStorage(val used: Long, val limit: Long) {
    val full get() = limit > 0 && used >= limit
    /** 90 % or more of the limit: time to warn. */
    val nearlyFull get() = limit > 0 && used >= limit * 0.9
}

/** "Every episode": a Dispatcharr series rule. */
data class SeriesRule(val title: String, val channelId: String, val tvgId: String, val epgSourceId: String?)

/** What a stream carries: from Dispatcharr's probe, or from what the player decoded. */
data class StreamInfo(
    val width: Int,
    val height: Int,
    val fps: Double,
    val video: String,
    val audio: String,
    val channels: String,
    val kbps: Int,
)
