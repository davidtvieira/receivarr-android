package tv.receivarr.companion

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import tv.receivarr.app.core.model.Account
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.model.Provider
import tv.receivarr.app.core.model.ServerConfig
import tv.receivarr.app.core.model.Session
import tv.receivarr.app.core.util.isoMillis
import tv.receivarr.app.core.companion.CompanionAbout
import tv.receivarr.app.core.companion.CompanionClient
import tv.receivarr.app.core.companion.SessionResult
import tv.receivarr.app.core.net.Http
import tv.receivarr.app.core.net.RecordingsClient
import tv.receivarr.app.core.net.obj
import tv.receivarr.app.core.net.objects
import tv.receivarr.app.core.net.str
import tv.receivarr.app.core.net.int
import tv.receivarr.app.core.net.bool
import tv.receivarr.app.core.net.child
import kotlinx.serialization.json.add

/**
 * The optional companion server: per-person recordings and the synced settings.
 * Everything else the app asks of Dispatcharr itself.
 */
class CompanionApi(override val baseUrl: String) : CompanionClient {

    override suspend fun about(): CompanionAbout? = runCatching {
        val o = Http.getJson("$baseUrl/about.json", client = Http.quick).obj() ?: return null
        CompanionAbout(o.str("dispatcharr"), o.str("supported"))
    }.getOrNull()

    override suspend fun config(): ServerConfig {
        val o = Http.getJson("$baseUrl/config.json").obj() ?: return ServerConfig()
        val epg = o.child("epg")
        val player = o.child("player")
        val guide = o.child("guide")
        val d = ServerConfig()
        return ServerConfig(
            epgTtlHours = epg?.int("ttlHours", d.epgTtlHours) ?: d.epgTtlHours,
            recordings = o.bool("recordings"),
            catchup = o.bool("catchup", true),
            rewindHours = player?.int("rewindHours", d.rewindHours) ?: d.rewindHours,
            startBufferMs = player?.int("startBufferMs", d.startBufferMs) ?: d.startBufferMs,
            guidePastHours = guide?.int("pastHours", d.guidePastHours) ?: d.guidePastHours,
            guideFutureHours = guide?.int("futureHours", d.guideFutureHours) ?: d.guideFutureHours,
            maxRecordings = if (o.str("maxRecordings") == "account") -1 else o.int("maxRecordings"),
            thumbnails = o.bool("thumbnails"),
        )
    }

    /** Opens a session. Null token + retry means Dispatcharr is rate-limiting logins. */
    override suspend fun session(c: Credentials): SessionResult {
        val o = Http.postJson("$baseUrl/session", credentials(c)).obj() ?: return SessionResult.Failed
        val token = o.str("token") ?: return if (o.bool("retry")) SessionResult.RetryLater else SessionResult.Failed
        val dvr = when (o.str("dvr")) {
            "manage" -> DvrAccess.MANAGE
            "view" -> DvrAccess.VIEW
            else -> DvrAccess.NONE
        }
        return SessionResult.Ok(Session(token, o.int("level"), dvr, o.child("account")?.let(::account)))
    }

    override suspend fun profile(c: Credentials, set: Map<String, JsonElement>, add: Map<String, JsonElement>): Map<String, JsonElement>? {
        val body = buildJsonObject {
            put("u", c.username)
            put("p", c.password)
            if (set.isNotEmpty()) put("set", JsonObject(set))
            if (add.isNotEmpty()) put("add", JsonObject(add))
        }
        return Http.postJson("$baseUrl/profile", body).obj()?.child("profile")
    }

    override suspend fun refresh(c: Credentials) {
        Http.postJson("$baseUrl/refresh", credentials(c))
    }

    private fun account(a: JsonObject) = Account(
        providers = (a["providers"] as? JsonArray)?.objects()?.mapNotNull { p ->
            isoMillis(p.str("expires"))?.let { Provider(p.str("name") ?: "", it, p.int("streams")) }
        },
        name = a.str("name"),
        email = a.str("email"),
        streamLimit = a.int("streamLimit"),
        catchup = a.bool("catchup", true),
        movies = a.bool("movies"),
        series = a.bool("series"),
        hideAdult = a.bool("hideAdult"),
    )

    private fun credentials(c: Credentials) = buildJsonObject {
        put("u", c.username)
        put("p", c.password)
    }

    override fun recordings(token: () -> String?): RecordingsClient = CompanionRecordingsApi(baseUrl, token)
}
