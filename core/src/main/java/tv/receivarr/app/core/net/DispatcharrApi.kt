package tv.receivarr.app.core.net

import java.io.IOException
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.Group
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.model.XtreamAccount

/** Why a sign-in was refused; the UI maps each to a sentence. */
sealed class LoginError : Exception() {
    data object Forbidden : LoginError()
    data object WrongLogin : LoginError()
    data class Inactive(val status: String) : LoginError()
    data object Unreachable : LoginError()
}

/**
 * Everything the app asks Dispatcharr directly: the public version endpoint and
 * the Xtream API (account, channels, groups, guide), with the viewer's own login.
 */
class DispatcharrApi(
    private val baseUrl: String,
    /** A provider's own server (Simple mode), not Dispatcharr: its catch-up times are on its own clock. */
    private val provider: Boolean = false,
) : ChannelSource {

    /** The provider's timezone, as its last login answer said. */
    @Volatile private var clock: ZoneId? = null

    override suspend fun version(): String? = try {
        Http.getJson("$baseUrl/api/core/version/", client = Http.quick).obj()?.str("version")
    } catch (e: CancellationException) {
        throw e // not an answer: nothing to say about the server
    } catch (_: Exception) {
        null
    }

    /** Checks the login; throws [LoginError]. */
    override suspend fun login(c: Credentials): XtreamAccount {
        val root = try {
            Http.getJson(playerApi(c).toString()).obj()
        } catch (e: CancellationException) {
            throw e // the caller moved on (e.g. another channel): not an answer at all
        } catch (e: HttpException) {
            // Only "unauthorised" means a wrong login; a busy or failing server (5xx, 429…) doesn't.
            throw when (e.code) {
                401 -> LoginError.WrongLogin
                403 -> LoginError.Forbidden
                else -> LoginError.Unreachable
            }
        } catch (e: IOException) {
            throw LoginError.Unreachable
        } catch (e: Exception) {
            throw LoginError.Unreachable // not JSON: not a proper answer, so nothing to conclude
        }
        val user = root?.child("user_info") ?: throw LoginError.WrongLogin
        clock = root.child("server_info")?.str("timezone")?.let { runCatching { ZoneId.of(it) }.getOrNull() }
        if (user.int("auth") != 1) throw LoginError.WrongLogin
        val status = user.str("status") ?: "Active"
        if (!status.equals("Active", ignoreCase = true)) throw LoginError.Inactive(status)
        return XtreamAccount(status, user.int("max_connections"), user.int("active_cons"), user.long("exp_date").takeIf { it > 0 }?.times(1000))
    }

    override suspend fun groups(c: Credentials): List<Group> =
        Http.getJson(playerApi(c, "get_live_categories").toString()).objects()
            .mapNotNull { o -> o.str("category_id")?.let { Group(it, o.str("category_name") ?: it) } }

    override suspend fun channels(c: Credentials): List<Channel> =
        Http.getJson(playerApi(c, "get_live_streams").toString()).objects()
            .mapNotNull { o ->
                val id = o.str("stream_id") ?: return@mapNotNull null
                Channel(
                    id = id,
                    name = o.str("name") ?: id,
                    num = o.int("num"),
                    archiveDays = if (o.int("tv_archive") == 1) o.int("tv_archive_duration") else 0,
                    groupId = o.str("category_id") ?: "",
                    // Dispatcharr gives every logo itself: one from another site is not asked for.
                    icon = o.str("stream_icon")?.let(::rebase)?.takeIf { provider || it.startsWith("$baseUrl/") },
                    epgId = o.str("epg_channel_id"),
                )
            }
            .sortedBy { it.num }

    /** Downloads and parses the whole XMLTV guide, keeping only [window]. */
    override suspend fun guide(c: Credentials, window: LongRange): Map<String, List<Programme>> {
        val url = "$baseUrl/xmltv.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", c.username)
            .addQueryParameter("password", c.password)
            .build()
        val req = Request.Builder().url(url).build()
        return Http.execute(Http.client.newBuilder().readTimeout(Duration.ofSeconds(120)).build(), req) {
            XmltvParser.parse(it.body.byteStream(), window)
        }.mapValues { (_, list) -> list.map { p -> p.image?.let { p.copy(image = rebase(it)) } ?: p } }
    }

    // --- Stream addresses ---------------------------------------------------

    override fun liveUrl(c: Credentials, channelId: String, hls: Boolean): String =
        "$baseUrl/live/${enc(c.username)}/${enc(c.password)}/$channelId.${if (hls) "m3u8" else "ts"}"

    /** Catch-up: [startUtc] as "YYYY-MM-DD:HH-MM" in UTC, [minutes] the length to play. */
    override fun timeshiftUrl(c: Credentials, channelId: String, startUtc: String, minutes: Int): String =
        "$baseUrl/timeshift/${enc(c.username)}/${enc(c.password)}/$minutes/${onItsClock(startUtc)}/$channelId.ts"

    private fun onItsClock(startUtc: String): String {
        val zone = clock?.takeIf { provider } ?: return startUtc
        return runCatching { LocalDateTime.parse(startUtc, TIMESHIFT).atZone(ZoneOffset.UTC).withZoneSameInstant(zone).format(TIMESHIFT) }
            .getOrDefault(startUtc)
    }

    private fun playerApi(c: Credentials, action: String? = null): HttpUrl =
        "$baseUrl/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", c.username)
            .addQueryParameter("password", c.password)
            .apply { if (action != null) addQueryParameter("action", action) }
            .build()

    private fun enc(s: String) = s.urlEncoded().replace("+", "%20") // a path segment, not a query

    /**
     * Dispatcharr's own links (logos under /api/ etc.) point at Dispatcharr's address;
     * this puts them on [baseUrl], so with a companion server they go through it too.
     * Links to other sites are left alone.
     */
    private fun rebase(url: String): String {
        val u = url.toHttpUrlOrNull() ?: return url
        if (DISPATCHARR_PATHS.none { u.encodedPath.startsWith(it) }) return url
        return baseUrl + u.encodedPath + (u.encodedQuery?.let { "?$it" } ?: "")
    }

    private companion object {
        val TIMESHIFT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")

        /** What the companion server forwards to Dispatcharr. */
        val DISPATCHARR_PATHS = listOf("/api/", "/proxy/", "/output/", "/player_api.php", "/live/", "/timeshift/", "/streaming/", "/xmltv.php")
    }
}
