package tv.receivarr.app.core.data

import android.content.Context
import android.util.Log
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel as Signal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.ServerConfig
import tv.receivarr.app.core.net.ChannelSource
import tv.receivarr.app.core.net.json
import tv.receivarr.app.core.util.HOUR_MS

/**
 * Channels, groups and the guide for the signed-in viewer.
 * The cached copy is used as it is until the refresh interval has passed (Settings, else
 * config.epgTtlHours); only then are channels and guide fetched again.
 */
class TvRepository(
    private val context: Context,
    /** A new guide arrived (off the main thread): pictures may have changed at the same addresses. */
    private val onGuideRefreshed: suspend () -> Unit,
) {

    /** As Dispatcharr gave it (and as cached). */
    private val _data = object {
        private val raw = MutableStateFlow(TvData())
        var value: TvData
            get() = raw.value
            set(v) { raw.value = v; publish() }
        fun update(f: (TvData) -> TvData) { value = f(raw.value) }
    }

    /**
     * Whether this account may use catch-up (Dispatcharr's per-user switch). When it may not,
     * every channel reads as having none, so no catch-up badge, replay or rewind shows anywhere.
     */
    private var catchupAllowed = true
    fun setCatchupAllowed(allowed: Boolean) {
        if (allowed == catchupAllowed) return
        catchupAllowed = allowed
        publish()
    }

    private val _view = MutableStateFlow(TvData())
    val data: StateFlow<TvData> = _view.asStateFlow()
    private fun publish() {
        // Here, so that a guide cached with repeats is cleaned too.
        val d = _data.value.withoutRepeats()
        _view.value = if (catchupAllowed) d else d.copy(channels = d.channels.map { if (it.archiveDays == 0) it else it.copy(archiveDays = 0) })
    }

    /** True while channels or the guide are being fetched. */
    val loading: StateFlow<Boolean> get() = _loading
    private val _loading = MutableStateFlow(false)

    /** Wakes [keepFresh]: "Refresh now", a new interval, or the app coming back into sight. */
    private val wake = Signal<Unit>(Signal.CONFLATED)
    @Volatile private var forced = false
    @Volatile private var visible = true
    /** When channels or guide were last asked for, whether or not it worked. */
    private var attemptedAt = 0L

    /** How many fetches have ended, come or not: one that fails at once shows nowhere else ([loading] is on and off before anyone looks). */
    private val _ended = MutableStateFlow(0)
    val ended: StateFlow<Int> = _ended.asStateFlow()

    /** Why the last guide fetch failed; null once one came. */
    @Volatile var guideError: Throwable? = null
        private set

    /** Settings > Refresh now: the only way to fetch before the interval has passed. */
    fun refreshNow() { forced = true; wake.trySend(Unit) }

    /** The interval setting changed: count again. */
    fun reschedule() { wake.trySend(Unit) }

    /** Nothing is fetched while the app is out of sight. */
    fun setVisible(on: Boolean) { visible = on; wake.trySend(Unit) }

    /** Kept with the app's own files: Android may empty the cache folder whenever it wants room. */
    private fun cacheFile(user: String) = File(context.filesDir, "tv-${user.hashCode()}.json")

    /** The viewer's saved copy, if it came from [from]: another server's channels and guide are dropped. */
    suspend fun loadCache(user: String, from: String) = withContext(Dispatchers.IO) {
        val f = cacheFile(user)
        // Where older versions kept it.
        val old = File(context.cacheDir, f.name)
        if (!f.exists() && old.exists()) old.renameTo(f)
        if (f.exists()) runCatching { _data.value = json.decodeFromString<TvData>(f.readText()) }
            .onFailure { f.delete() }
        // A copy saved before this was noted is taken to be this server's.
        val saved = _data.value.from
        if (saved.isNotEmpty() && saved != from) clear()
        _data.update { it.copy(from = from) }
    }

    /** True when the saved copy is enough to open with: channels, and a guide that hasn't run out. */
    fun canOpenFromCache(): Boolean {
        val d = _data.value
        val now = System.currentTimeMillis()
        return !d.isEmpty && d.guideLoadedAt > 0 &&
            (d.guide.isEmpty() || d.guide.values.any { list -> list.any { it.end > now } })
    }

    fun clear() {
        _data.value = TvData()
        attemptedAt = 0
    }

    /**
     * Runs until cancelled (the session ends). Sleeps until the interval has passed since the last
     * fetch, by the clock, and fetches then only if the app is in sight (else when it is back).
     * [hours] is this device's interval (0 = the server's EPG TTL).
     */
    suspend fun keepFresh(api: ChannelSource, c: Credentials, hours: () -> Int, config: () -> ServerConfig) {
        while (true) {
            val d = _data.value
            val ttl = ttlOf(hours(), config())
            val wait = maxOf(minOf(d.channelsLoadedAt, d.guideLoadedAt), attemptedAt) + ttl - System.currentTimeMillis()
            if (forced || (visible && wait <= 0)) {
                forced = false
                refreshDue(api, c, hours(), config(), force = true)
            } else {
                withTimeoutOrNull(if (visible) wait else Long.MAX_VALUE) { wake.receive() }
            }
        }
    }

    private fun ttlOf(hours: Int, cfg: ServerConfig) = (hours.takeIf { it > 0 } ?: cfg.epgTtlHours) * HOUR_MS

    /** Fetches the channels and the guide, whichever is missing or stale ([force]: both). True when it fetched. */
    suspend fun refreshDue(
        api: ChannelSource, c: Credentials, hours: Int, cfg: ServerConfig, force: Boolean = false,
        onStep: (Float) -> Unit = {},
    ): Boolean {
        val now = System.currentTimeMillis()
        val d = _data.value
        val ttl = ttlOf(hours, cfg)
        val channelsDue = force || d.isEmpty || now - d.channelsLoadedAt > ttl
        val guideDue = force || d.guide.isEmpty() || now - d.guideLoadedAt > ttl
        if (!channelsDue && !guideDue) return false
        attemptedAt = now
        _loading.value = true
        if (channelsDue) refreshChannels(api, c)
        onStep(0.4f)
        // With the guide, the pictures too: logos keep their address when they change.
        if (guideDue && refreshGuide(api, c, cfg)) withContext(Dispatchers.IO) { onGuideRefreshed() }
        _loading.value = false
        _ended.update { it + 1 }
        return true
    }

    suspend fun refreshChannels(api: ChannelSource, c: Credentials) = runCatching {
        val groups = api.groups(c)
        val channels = api.channels(c)
        // An empty answer never replaces a list there already is.
        check(channels.isNotEmpty() || _data.value.channels.isEmpty()) { "no channels in the answer" }
        _data.update { it.copy(channels = channels, groups = groups, channelsLoadedAt = System.currentTimeMillis()) }
        save(c.username)
    }.onFailure { Log.w(TAG, "channels refresh failed", it) }

    private suspend fun refreshGuide(api: ChannelSource, c: Credentials, cfg: ServerConfig): Boolean {
        val ok = runCatching {
            val now = System.currentTimeMillis()
            // Keep programmes that ended up to a day back (catch-up), and the configured future.
            val window = (now - maxOf(24, cfg.guidePastHours) * HOUR_MS)..(now + cfg.guideFutureHours * HOUR_MS)
            val guide = api.guide(c, window)
            check(guide.isNotEmpty() || _data.value.guide.isEmpty()) { "an empty guide" }
            _data.update { it.copy(guide = mergeGuide(it.guide, guide, window.first), guideLoadedAt = System.currentTimeMillis()) }
            save(c.username)
            guideError = null
            Log.i(TAG, "guide: ${guide.size} channels, ${guide.values.sumOf { it.size }} programmes")
        }.onFailure { guideError = it; Log.w(TAG, "guide refresh failed", it) }.isSuccess
        return ok
    }

    private suspend fun save(user: String) = withContext(Dispatchers.IO) {
        // Written aside and moved into place: an app killed halfway leaves the last whole copy.
        runCatching {
            val f = cacheFile(user)
            val next = File(f.path + ".new")
            next.writeText(json.encodeToString(TvData.serializer(), _data.value))
            next.renameTo(f)
        }
    }

    private companion object {
        const val TAG = "TvRepository"
    }
}
