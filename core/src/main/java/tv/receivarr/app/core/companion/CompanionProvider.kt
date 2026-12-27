package tv.receivarr.app.core.companion

import kotlinx.serialization.json.JsonElement
import tv.receivarr.app.core.data.SyncedSettings
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.ServerConfig
import tv.receivarr.app.core.model.Session
import tv.receivarr.app.core.net.RecordingsClient

/**
 * The companion as the app sees it: per-person recordings and the synced settings.
 * The code is in the companion module; an app without it passes none to CoreContainer.
 */
interface CompanionProvider {
    /** The companion at [url]. */
    fun client(url: String): CompanionClient
}

interface CompanionClient {
    val baseUrl: String

    /** Null when nothing there answers as a companion. */
    suspend fun about(): CompanionAbout?

    suspend fun config(): ServerConfig

    /** Opens a session. */
    suspend fun session(c: Credentials): SessionResult

    /**
     * What the server keeps of the viewer's settings (see [SyncedSettings]), after merging [set] into it
     * and putting what is in [add] first in its history. Null when it doesn't answer as expected.
     */
    suspend fun profile(c: Credentials, set: Map<String, JsonElement> = emptyMap(), add: Map<String, JsonElement> = emptyMap()): Map<String, JsonElement>?

    /** "Refresh now": the companion reads the guide again too, for new pictures. */
    suspend fun refresh(c: Credentials)

    /** Dispatcharr's DVR as the viewer of the session [token] belongs to. */
    fun recordings(token: () -> String?): RecordingsClient
}

data class CompanionAbout(val dispatcharr: String?, val supported: String?)

/** Null token + retry means Dispatcharr is rate-limiting logins: [RetryLater]. */
sealed interface SessionResult {
    data class Ok(val session: Session) : SessionResult
    data object RetryLater : SessionResult
    data object Failed : SessionResult
}
