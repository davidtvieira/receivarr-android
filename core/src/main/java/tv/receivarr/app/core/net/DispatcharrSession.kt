package tv.receivarr.app.core.net

import tv.receivarr.app.core.util.HOUR_MS
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.util.MINUTE_MS

/**
 * The viewer signed in to Dispatcharr's own API (the Xtream login is also the Dispatcharr
 * login), used in Dispatcharr mode. The token is renewed before it runs out and once on a 401, with
 * the refresh token: Dispatcharr takes only 3 logins a minute, so the password is sent as rarely as can be.
 */
class DispatcharrSession(val baseUrl: String, private val c: Credentials) {

    /** What this viewer may do and their stream limit, from Dispatcharr (null until [me] ran). */
    data class Me(val dvr: DvrAccess, val admin: Boolean, val streamLimit: Int)

    val username get() = c.username

    private val lock = Mutex()
    @Volatile private var access: String? = null
    @Volatile private var accessAt = 0L
    private var refresh: String? = null
    private var refreshAt = 0L
    private var me: Me? = null

    /**
     * Dispatcharr's own login doesn't take this password: the viewer got in with their XC password and the
     * Dispatcharr one is another. Never asked again by itself, only after [askAgain].
     */
    @Volatile var refused = false
        private set
    @Volatile private var once = false

    /** The last try got no real answer (Dispatcharr down, or it has had its 3 logins this minute). */
    @Volatile var unanswered = false
        private set

    /**
     * The viewer asks: one more try with the password itself. It may be right by now, or have been
     * changed (the token kept here goes on working after that).
     */
    fun askAgain() { once = true }

    suspend fun get(path: String): JsonElement = authed { Http.getJson("$baseUrl$path", it) }

    /** A list, whether or not Dispatcharr pages it. */
    suspend fun rows(path: String): List<JsonObject> =
        get(path).let { e -> if (e is JsonArray) e.objects() else e.obj()?.get("results").objects() }

    /** The viewer's own record. */
    suspend fun user(): JsonObject = get("/api/accounts/users/me/").obj() ?: throw RecordingRefused("No user", 502)

    /** Dispatcharr's own DVR rule (apps/channels/dvr_access.py). */
    suspend fun me(): Me = me ?: run {
        val o = user()
        val level = o.int("user_level")
        val superuser = o.bool("is_superuser")
        val dvr = when {
            level >= 10 || superuser -> DvrAccess.MANAGE
            level < 1 -> DvrAccess.NONE
            else -> when (o.child("custom_properties")?.str("dvr_access")) {
                "none" -> DvrAccess.NONE
                "manage" -> DvrAccess.MANAGE
                else -> DvrAccess.VIEW
            }
        }
        Me(dvr, level >= 10 || superuser, o.int("stream_limit")).also { me = it }
    }

    suspend fun token(force: Boolean = false): String = lock.withLock {
        val t = access
        if (!force && !once && t != null && System.currentTimeMillis() - accessAt < ACCESS_MS) return t
        if (refused && !once) throw RecordingRefused("Sign-in to the server failed", 401)
        if (!once) renewed()?.let { return it }
        once = false
        val o = try {
            Http.postJson("$baseUrl/api/accounts/token/", buildJsonObject {
                put("username", c.username)
                put("password", c.password)
            }).obj()
        } catch (e: IOException) {
            unanswered = (e as? HttpException)?.code != 401
            if (!unanswered) refused = true
            throw e
        }
        unanswered = false
        refused = false
        val fresh = o?.str("access") ?: throw RecordingRefused("Sign-in to the server failed", 401)
        access = fresh
        accessAt = System.currentTimeMillis()
        refresh = o.str("refresh")
        refreshAt = accessAt
        fresh
    }

    /** A new access token for the refresh token; null when there is none, or it isn't taken. */
    private suspend fun renewed(): String? {
        val kept = refresh?.takeIf { System.currentTimeMillis() - refreshAt < REFRESH_MS } ?: return null
        val o = try {
            Http.postJson("$baseUrl/api/accounts/token/refresh/", buildJsonObject { put("refresh", kept) }).obj()
        } catch (_: IOException) {
            return null
        }
        val fresh = o?.str("access") ?: return null
        access = fresh
        accessAt = System.currentTimeMillis()
        o.str("refresh")?.let {
            refresh = it
            refreshAt = accessAt
        }
        return fresh
    }

    suspend fun <T> authed(block: suspend (String) -> T): T = try {
        block(token())
    } catch (e: HttpException) {
        if (e.code != 401 || refused) throw e
        block(token(force = true))
    }

    private companion object {
        /** Renewed before Dispatcharr's own lifetimes run out: 30 min and a day. */
        const val ACCESS_MS = 25 * MINUTE_MS
        const val REFRESH_MS = 23 * HOUR_MS
    }
}
