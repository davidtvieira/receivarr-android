package tv.receivarr.app.core.net

import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.Group
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.model.XtreamAccount

/**
 * Where channels come from: Dispatcharr or a provider's Xtream Codes login ([DispatcharrApi]), or an
 * M3U playlist ([M3uSource]).
 */
interface ChannelSource {
    /** Dispatcharr's version; null from anything that isn't Dispatcharr, or doesn't answer. */
    suspend fun version(): String?

    /** Checks the login (or that the playlist can be read); throws [LoginError]. */
    suspend fun login(c: Credentials): XtreamAccount
    suspend fun groups(c: Credentials): List<Group>
    suspend fun channels(c: Credentials): List<Channel>
    suspend fun guide(c: Credentials, window: LongRange): Map<String, List<Programme>>
    fun liveUrl(c: Credentials, channelId: String, hls: Boolean = false): String

    /** Catch-up: [startUtc] as "YYYY-MM-DD:HH-MM" in UTC, [minutes] the length to play. */
    fun timeshiftUrl(c: Credentials, channelId: String, startUtc: String, minutes: Int): String
}
