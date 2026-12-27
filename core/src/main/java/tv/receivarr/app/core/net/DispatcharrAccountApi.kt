package tv.receivarr.app.core.net

import kotlinx.serialization.json.JsonPrimitive
import tv.receivarr.app.core.model.Account
import tv.receivarr.app.core.model.Provider
import tv.receivarr.app.core.model.Session
import tv.receivarr.app.core.model.StreamInfo
import tv.receivarr.app.core.util.isoMillis

/** [country] is a two-letter code. */
data class PublicIp(val ip: String, val country: String?, val city: String?)

/** What the viewer can read from Dispatcharr itself: account page, public IP and the source's details. */
class DispatcharrAccountApi(private val dispatcharr: DispatcharrSession) {

    /**
     * The account page, straight from Dispatcharr as the viewer: level, recording access, name, email, subscriptions (Standard and
     * up; null for Streamers, whom Dispatcharr refuses) and the public IP Dispatcharr goes out from.
     */
    suspend fun info(): Pair<Session, PublicIp?> {
        val o = dispatcharr.user()
        val level = o.int("user_level")
        val me = dispatcharr.me()
        val cp = o.child("custom_properties")
        val providers = if (level < 1) null else runCatching { providers() }.getOrNull()
        val account = Account(
            providers = providers,
            name = listOfNotNull(o.str("first_name"), o.str("last_name")).filter { it.isNotBlank() }.joinToString(" ").ifBlank { null },
            email = o.str("email")?.ifBlank { null },
            streamLimit = o.int("stream_limit"),
            catchup = cp?.get("catchup_enabled")?.let { (it as? JsonPrimitive)?.content != "false" } ?: true,
            movies = cp?.bool("vod_movies_enabled") ?: false,
            series = cp?.bool("vod_series_enabled") ?: false,
            hideAdult = cp?.bool("hide_adult_content") ?: false,
        )
        val ip = runCatching {
            val e = dispatcharr.get("/api/core/settings/env/").obj()
            val v = e?.str("public_ip")
            if (v.isNullOrBlank() || v.startsWith("Error")) null else PublicIp(v, e.str("country_code"), e.str("city"))
        }.getOrNull()
        return Session("", level, me.dvr, account) to ip
    }

    /**
     * The providers behind this viewer's channels and when each runs out, numbered by expiry
     * (Provider 1, 2…): only expiry and stream count, never names, logins or URLs.
     */
    private suspend fun providers(): List<Provider> {
        val list = dispatcharr.rows("/api/m3u/accounts/")
        val chans = dispatcharr.rows("/api/channels/channels/?page_size=10000&include_streams=true")
        val mine = chans.flatMap { ch -> ch["streams"].objects().mapNotNull { it.int("m3u_account").takeIf { id -> id != 0 } } }.toSet()
        return list.filter { a -> a.bool("is_active", true) && (mine.isEmpty() || a.int("id") in mine) }
            .flatMap { a -> a["profiles"].objects() }
            .filter { pr -> pr.bool("is_active", true) && !pr.str("exp_date").isNullOrBlank() }
            .mapNotNull { pr ->
                isoMillis(pr.str("exp_date"))?.let { it to pr.int("max_streams") }
            }
            .sortedBy { it.first }
            .mapIndexed { i, (at, streams) -> Provider("Provider ${i + 1}", at, streams) }
    }

    private val uuids = mutableMapOf<String, String>()

    /**
     * Dispatcharr's own probe of the source playing on [channelId] (resolution, frame rate, codecs,
     * bitrate). Admins get the source playing right now (Dispatcharr's live status is admin-only);
     * everyone else the one Dispatcharr probed last. Null when unknown or not allowed.
     */
    suspend fun streamInfo(channelId: String): StreamInfo? {
        val rows = dispatcharr.rows("/api/channels/channels/$channelId/streams/stats/")
            .filter { it.child("stream_stats")?.isNotEmpty() == true }
        if (rows.isEmpty()) return null
        val live = liveStreamId(channelId)
        val pick = rows.firstOrNull { it.int("id") == live }
            ?: rows.maxByOrNull { isoMillis(it.str("stream_stats_updated_at")) ?: 0L } ?: return null
        val s = pick.child("stream_stats") ?: return null
        fun num(key: String) = (s[key] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0
        return StreamInfo(
            width = s.int("width"), height = s.int("height"), fps = num("source_fps"),
            video = s.str("video_codec").orEmpty(), audio = s.str("audio_codec").orEmpty(), channels = s.str("audio_channels").orEmpty(),
            kbps = (num("ffmpeg_output_bitrate").takeIf { it > 0 } ?: (num("video_bitrate") + num("audio_bitrate"))).toInt(),
        )
    }

    private suspend fun liveStreamId(channelId: String): Int? {
        if (!dispatcharr.me().admin) return null
        val uuid = uuids[channelId] ?: dispatcharr.get("/api/channels/channels/$channelId/").obj()?.str("uuid")?.also { uuids[channelId] = it } ?: return null
        return runCatching { dispatcharr.get("/proxy/ts/status/$uuid").obj()?.int("stream_id") }.getOrNull()?.takeIf { it != 0 }
    }
}
