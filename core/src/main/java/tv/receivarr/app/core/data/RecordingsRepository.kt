package tv.receivarr.app.core.data

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import tv.receivarr.core.R
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.model.RecordingStorage
import tv.receivarr.app.core.model.SeriesRule
import tv.receivarr.app.core.net.DispatcharrRecordingsApi
import tv.receivarr.app.core.net.DispatcharrSession
import tv.receivarr.app.core.net.Http
import tv.receivarr.app.core.net.RecordingRefused
import tv.receivarr.app.core.net.RecordingsClient

data class RecordingsData(
    val recordings: List<Recording> = emptyList(),
    val series: List<SeriesRule> = emptyList(),
    val loaded: Boolean = false,
    val storage: RecordingStorage? = null,
)

/**
 * Dispatcharr's recordings: through the companion server when there is one (its session's DVR
 * access, and the server has recordings on), else straight from Dispatcharr's own recordings
 * API (Dispatcharr mode: the access Dispatcharr gives this login). Refreshed every 60 s, every
 * 30 s while the Recordings page is open ([fast]).
 */
class RecordingsRepository(
    private val session: SessionManager,
    private val toasts: Toasts,
    private val scope: CoroutineScope,
) {
    private val _data = MutableStateFlow(RecordingsData())
    val data: StateFlow<RecordingsData> = _data.asStateFlow()

    /** Set while the Recordings page is on screen. */
    val fast = MutableStateFlow(false)

    /** What this viewer may do with recordings (none: no Recordings page). */
    val access: StateFlow<DvrAccess> get() = _access
    private val _access = MutableStateFlow(DvrAccess.NONE)

    val available get() = api != null
    val canManage get() = _access.value == DvrAccess.MANAGE

    /** Dispatcharr mode's client and what Dispatcharr said about this login (null: not asked yet). */
    private var direct: DispatcharrRecordingsApi? = null
    private var directKey: String? = null
    private var directMe: DispatcharrSession.Me? = null
    private var directSession: DispatcharrSession? = null

    /** The client for Dispatcharr mode, made again when the server or login changes. */
    private fun directClient(): DispatcharrRecordingsApi? {
        val c = session.credentials ?: return null
        val base = session.servers?.takeUnless { it.simple }?.dispatcharr ?: return null
        val key = "$base|${c.username}|${c.password.hashCode()}"
        if (key != directKey) {
            val signedIn = (session.viewer() ?: DispatcharrSession(base, c)).also { directSession = it }
            direct = DispatcharrRecordingsApi(signedIn).also { d -> Http.authorise = d::tokenFor }
            directKey = key
            directMe = null
        }
        return direct
    }

    private val api: RecordingsClient?
        get() {
            val companion = session.companion
            if (companion == null) {
                val d = directClient() ?: return null
                return d.takeIf { (directMe?.dvr ?: DvrAccess.NONE) != DvrAccess.NONE }
            }
            val s = session.session.value ?: return null
            if (!session.config.value.recordings || s.dvr == DvrAccess.NONE) return null
            return companion.recordings { session.session.value?.token }
        }

    /** Works out [access]: the companion session's, or (Dispatcharr mode) asked of Dispatcharr. */
    suspend fun updateAccess() {
        val companion = session.companion
        _access.value = if (companion != null) {
            Http.authorise = companion.recordings { session.session.value?.token }.let { it::tokenFor }
            val s = session.session.value
            if (s == null || !session.config.value.recordings) DvrAccess.NONE else s.dvr
        } else {
            val d = directClient()
            if (d == null) DvrAccess.NONE
            else runCatching { checkNotNull(directSession).me() }.onSuccess { directMe = it }.getOrNull()?.dvr ?: DvrAccess.NONE
        }
    }

    private var poll: Job? = null
    private var storageAt = 0L

    fun start() {
        if (poll != null) return
        poll = scope.launch {
            combine(fast, session.session, session.config) { quick, _, _ -> quick }.collectLatest { quick ->
                var retry = 5_000L
                while (true) {
                    refresh()
                    // Until the list has arrived once, a failure is tried again soon.
                    if (available && !_data.value.loaded) {
                        delay(retry)
                        retry = minOf(retry * 2, 30_000)
                    } else {
                        delay(if (quick) 30_000 else 60_000)
                    }
                }
            }
        }
    }

    suspend fun refresh() {
        updateAccess()
        val api = api ?: return run { _data.value = RecordingsData() }
        // Storage: on every refresh while the page is open (on opening it and every 30 s), else
        // every 2 min.
        val now = System.currentTimeMillis()
        // Storage: companion mode only (Dispatcharr mode has none to show).
        // Also while there is none: two refreshes can overlap, and the later one must not lose it.
        val askStorage = session.companion != null && (fast.value || _data.value.storage == null || now - storageAt >= STORAGE_EVERY_MS)
        runCatching {
            withSession {
                val st = when {
                    session.companion == null -> null
                    askStorage -> it.storage().also { storageAt = now }
                    else -> _data.value.storage
                }
                RecordingsData(it.list(), it.series(), loaded = true, storage = st)
            }
        }
            .onSuccess {
                // Just got full: say so once.
                val wasFull = _data.value.storage?.full == true
                _data.value = it
                if (it.storage?.full == true && !wasFull) toasts.error(R.string.rec_storage_full_toast)
            }
            .onFailure { Log.w(TAG, "refresh failed", it) }
    }

    fun fileUrl(id: Int) = api?.fileUrl(id)

    /**
     * Live recordings that hold one of this account's streams without Dispatcharr counting them.
     * Dispatcharr records through its own proxy with no user: with a stream limit set on the
     * account, its count is the account's own streams only, so its running recordings are added;
     * without one, the count is every stream on the server and already has them.
     */
    fun uncountedStreams(): Int {
        val limit = if (session.companion != null) session.session.value?.account?.streamLimit ?: 0 else directMe?.streamLimit ?: 0
        if (limit <= 0) return 0
        return _data.value.recordings.count { it.mine && it.status == RecordingStatus.RECORDING }
    }

    /** Runs an action; the server's refusal is shown as is, in a red toast. */
    fun act(done: Int? = null, block: suspend (RecordingsClient) -> Unit) {
        val api = api ?: return
        scope.launch {
            try {
                withSession(block)
                done?.let { toasts.info(it) }
            } catch (e: RecordingRefused) {
                // The companion's own words are English and technical: logged here; the viewer
                // gets a sentence in the app's language (the two limits by name).
                Log.w(TAG, "refused (${e.code}): ${e.message}")
                when (e.code) {
                    507 -> toasts.error(R.string.rec_storage_full_toast)
                    409 -> toasts.error(R.string.rec_too_many)
                    // The account may watch recordings but not make, stop or delete them.
                    401, 403 -> toasts.error(R.string.rec_no_permission)
                    else -> toasts.error(errorText(e.code))
                }
            } catch (e: Exception) {
                Log.w(TAG, "action failed", e)
                toasts.error(errorText(e))
            }
            refresh()
        }
    }

    /** Runs [block]; when the companion has lost the session (401), signs in to it again and retries once. */
    private suspend fun <T> withSession(block: suspend (RecordingsClient) -> T): T {
        val first = api ?: error("no recordings")
        return try {
            block(first)
        } catch (e: RecordingRefused) {
            // The companion forgot the session (it restarted): open a new one and try once more.
            if (e.code != 401 || session.companion == null || !session.renewSession()) throw e
            block(api ?: throw e)
        }
    }

    companion object {
        const val TAG = "Recordings"
        const val STORAGE_EVERY_MS = 120_000L
    }
}
