package tv.receivarr.app.core.data

import java.util.Locale
import android.content.res.Configuration
import kotlinx.coroutines.flow.first
import androidx.annotation.VisibleForTesting
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.flow.map
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.net.Agent
import tv.receivarr.app.core.net.AgentKind

private val Context.store by preferencesDataStore("device")

/**
 * The saved addresses and the mode. [companion] is kept even in Dispatcharr mode
 * ([useCompanion] off), so Settings can switch back without setting up again.
 */
data class Servers(
    /** Dispatcharr's address; in Simple mode the provider's (Xtream Codes) or the playlist's (M3U). */
    val dispatcharr: String,
    val companion: String?,
    val useCompanion: Boolean = companion != null,
    val source: Source = Source.DISPATCHARR,
    /** An M3U playlist's guide, when it was given. */
    val guide: String? = null,
) {
    /** Simple mode: the viewer's own list, no Dispatcharr. */
    val simple: Boolean get() = source != Source.DISPATCHARR

    /** The companion in use: none in Dispatcharr mode. */
    val active: String? get() = companion?.takeIf { useCompanion }
}

enum class Source { DISPATCHARR, XTREAM, M3U }

enum class Accent { GREEN, OCEAN, VIOLET, AMBER, MONO }

/** How much video the player holds before it starts and while it plays; AUTO = the server's setting. */
enum class BufferSize(val startMs: Int?) { AUTO(null), SMALL(1_000), MEDIUM(3_000), LARGE(6_000), HUGE(12_000) }

/** Who decodes the video: the device's own chip, or software (the viewer's choice; never switched by itself). */
enum class VideoDecoder { HARDWARE, SOFTWARE }

/** [system]: dark or light as the device is set (phone and tablet); [dark] is then not read. */
data class Look(val dark: Boolean = true, val accent: Accent = Accent.MONO, val system: Boolean = false)

/** Rewind / forward, in seconds, until another is picked. */
const val DEFAULT_STEP_S = 5

/** Server addresses, look, player choices and the stored login: one set per TV, not per viewer. */
class DeviceSettings(private val context: Context) {

    private object Keys {
        val dispatcharr = stringPreferencesKey("dispatcharr_url")
        val companion = stringPreferencesKey("companion_url")
        val source = stringPreferencesKey("source")
        val guide = stringPreferencesKey("guide_url")
        val useCompanion = booleanPreferencesKey("use_companion")
        val user = stringPreferencesKey("username")
        /** Plain text, as versions before encryption saved it: only read, then replaced. */
        val plainPass = stringPreferencesKey("password")
        val pass = stringPreferencesKey("password_sealed")
        val dark = booleanPreferencesKey("dark")
        val themeSystem = booleanPreferencesKey("theme_system")
        val accent = stringPreferencesKey("accent")
        val refreshHours = intPreferencesKey("refresh_hours")
        val rewindStep = intPreferencesKey("rewind_step_s")
        val localRewind = intPreferencesKey("local_rewind_s")
        val searches = stringPreferencesKey("recent_searches")
        val autoFrameRate = booleanPreferencesKey("auto_frame_rate")
        val buffer = stringPreferencesKey("buffer_size")
        val decoder = stringPreferencesKey("video_decoder")
        val sleepMin = intPreferencesKey("sleep_minutes")
        val pip = booleanPreferencesKey("pip")
        val animations = booleanPreferencesKey("animations")
        val livePreview = booleanPreferencesKey("live_preview")
        val stretchPictures = booleanPreferencesKey("stretch_pictures")
        val pinHash = stringPreferencesKey("parental_pin")
        val pinTries = stringPreferencesKey("parental_tries")
        val locked = stringPreferencesKey("locked_channels")
        val syncedOf = stringPreferencesKey("synced_of")
        val agent = stringPreferencesKey("user_agent")
        val agentCustom = stringPreferencesKey("user_agent_custom")
        val seenNews = stringPreferencesKey("seen_news")
    }

    /** The part of [SyncedSettings] kept here; what was never picked is left out. */
    val synced: Flow<Map<String, JsonElement>> = combine(context.store.data, languageFlow(context)) { p, lang ->
        buildMap {
            if (p[Keys.themeSystem] == true) put("theme", JsonPrimitive("system"))
            else p[Keys.dark]?.let { put("theme", JsonPrimitive(if (it) "dark" else "light")) }
            p[Keys.accent]?.let { name -> ACCENT_NAMES.entries.firstOrNull { it.key.name == name }?.let { put("accent", JsonPrimitive(it.value)) } }
            if (lang != null) put("lang", JsonPrimitive(lang.ifEmpty { "auto" }))
            p[Keys.rewindStep]?.let { put("rewindStep", JsonPrimitive(it)) }
            p[Keys.stretchPictures]?.let { put("stretch", JsonPrimitive(it)) }
            p[Keys.searches]?.let { put("searches", SyncedSettings.strings(it.split('\n').filter(String::isNotBlank))) }
        }
    }

    /** Who the settings above were last synced for: another viewer's are not a change of theirs. */
    suspend fun syncedOf(): String? = context.store.data.first()[Keys.syncedOf]

    /** Takes over what the server says, for [user]. */
    suspend fun takeSynced(user: String, values: Map<String, JsonElement>) {
        context.store.edit { p ->
            p[Keys.syncedOf] = user
            SyncedSettings.text(values["theme"])?.let {
                p[Keys.themeSystem] = it == "system"
                if (it != "system") p[Keys.dark] = it == "dark"
            }
            SyncedSettings.text(values["accent"])?.let { name -> ACCENT_NAMES.entries.firstOrNull { it.value == name }?.let { p[Keys.accent] = it.key.name } }
            SyncedSettings.number(values["rewindStep"])?.let { p[Keys.rewindStep] = it }
            SyncedSettings.flag(values["stretch"])?.let { p[Keys.stretchPictures] = it }
            values["searches"]?.let { p[Keys.searches] = SyncedSettings.texts(it).joinToString("\n") }
        }
        SyncedSettings.text(values["lang"])?.let { setLanguageChoice(if (it in LANGUAGES) it else "") }
    }

    /** One viewer's searches are not the next one's. */
    suspend fun forgetSearches() = context.store.edit { it.remove(Keys.searches) }

    val servers: Flow<Servers?> = context.store.data.map { p ->
        p[Keys.dispatcharr]?.let {
            Servers(
                it, p[Keys.companion], p[Keys.useCompanion] ?: (p[Keys.companion] != null),
                Source.entries.firstOrNull { s -> s.name == p[Keys.source] } ?: Source.DISPATCHARR, p[Keys.guide],
            )
        }
    }

    val credentials: Flow<Credentials?> = context.store.data.map { p ->
        val u = p[Keys.user] ?: return@map null
        // Unreadable (the key is gone): empty, so the login is refused and asked for again.
        Credentials(u, p[Keys.pass]?.let(SecretBox::open) ?: p[Keys.plainPass].orEmpty())
    }

    val look: Flow<Look> = context.store.data.map { p ->
        Look(
            dark = p[Keys.dark] ?: true,
            // Never picked: whatever the device uses.
            system = p[Keys.themeSystem] ?: (p[Keys.dark] == null),
            accent = p[Keys.accent]?.let { runCatching { Accent.valueOf(it) }.getOrNull() } ?: Accent.MONO,
        )
    }

    /** How often channels and the EPG are fetched, in hours; 0 = as the server says. */
    val refreshHours: Flow<Int> = context.store.data.map { it[Keys.refreshHours] ?: 0 }

    /** How far one rewind / forward press moves, in seconds. */
    val rewindStepSec: Flow<Int> = context.store.data.map { it[Keys.rewindStep] ?: DEFAULT_STEP_S }

    /** Local rewind: how much of live TV is kept to go back to, in seconds; 0 = off. */
    val localRewindSec: Flow<Int> = context.store.data.map { it[Keys.localRewind] ?: 0 }

    suspend fun saveLocalRewind(s: Int) = context.store.edit { it[Keys.localRewind] = s }

    /** Recent searches on this device, newest first (one per line). */
    val recentSearches: Flow<List<String>> = context.store.data.map { p ->
        p[Keys.searches]?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    }

    /** Puts [query] first in the recent searches (no duplicates, at most 8). */
    suspend fun addSearch(query: String) = context.store.edit { p ->
        val old = p[Keys.searches]?.split('\n').orEmpty()
        p[Keys.searches] = (listOf(query) + old.filterNot { it.equals(query, ignoreCase = true) })
            .filter { it.isNotBlank() }.take(8).joinToString("\n")
    }

    /** Match the TV's refresh rate to the video's frame rate while playing (off by default). */
    val autoFrameRate: Flow<Boolean> = context.store.data.map { it[Keys.autoFrameRate] ?: false }

    val bufferSize: Flow<BufferSize> = context.store.data.map { p ->
        p[Keys.buffer]?.let { runCatching { BufferSize.valueOf(it) }.getOrNull() } ?: BufferSize.AUTO
    }

    suspend fun saveBufferSize(b: BufferSize) = context.store.edit { it[Keys.buffer] = b.name }

    val videoDecoder: Flow<VideoDecoder> = context.store.data.map { p ->
        p[Keys.decoder]?.let { runCatching { VideoDecoder.valueOf(it) }.getOrNull() } ?: VideoDecoder.HARDWARE
    }

    suspend fun saveVideoDecoder(d: VideoDecoder) = context.store.edit { it[Keys.decoder] = d.name }

    /** Who the app says it is to servers; on this device only. */
    val agent: Flow<Agent> = context.store.data.map { p ->
        Agent(AgentKind.entries.firstOrNull { it.name == p[Keys.agent] } ?: AgentKind.RECEIVARR, p[Keys.agentCustom].orEmpty())
    }

    suspend fun saveAgent(a: Agent) = context.store.edit {
        it[Keys.agent] = a.kind.name
        it[Keys.agentCustom] = a.custom
    }

    /** The last "What's new" this device was shown (or was new enough to skip). */
    val seenNews: Flow<String?> = context.store.data.map { it[Keys.seenNews] }

    suspend fun saveSeenNews(version: String) = context.store.edit { it[Keys.seenNews] = version }

    /** Sleep timer: minutes without a key press in the player before it asks and then stops; 0 = off. */
    val sleepMinutes: Flow<Int> = context.store.data.map { it[Keys.sleepMin] ?: 0 }

    suspend fun saveSleepMinutes(m: Int) = context.store.edit { it[Keys.sleepMin] = m }

    /** Picture-in-picture when leaving the app while watching (where the TV supports it). */
    val pip: Flow<Boolean> = context.store.data.map { it[Keys.pip] ?: true }

    suspend fun savePip(on: Boolean) = context.store.edit { it[Keys.pip] = on }

    /** Animations (fades, slides, focus growth); off for slow boxes and older TVs. */
    val animations: Flow<Boolean> = context.store.data.map { it[Keys.animations] ?: true }

    suspend fun saveAnimations(on: Boolean) = context.store.edit { it[Keys.animations] = on }

    /** Whether a programme on now plays in the TV Home's big card when its card is focused; it uses one stream. */
    val livePreview: Flow<Boolean> = context.store.data.map { it[Keys.livePreview] ?: true }

    suspend fun saveLivePreview(on: Boolean) = context.store.edit { it[Keys.livePreview] = on }

    /** The parental PIN, hashed (SHA-256); null = no PIN. On this TV only. */
    val pinHash: Flow<String?> = context.store.data.map { it[Keys.pinHash] }

    suspend fun savePinHash(hash: String?) = context.store.edit { p ->
        if (hash == null) p.remove(Keys.pinHash) else p[Keys.pinHash] = hash
    }

    /** Wrong PINs in a row, and when the last one was. */
    val pinTries: Flow<Pair<Int, Long>> = context.store.data.map { p ->
        val parts = p[Keys.pinTries]?.split(',').orEmpty()
        (parts.getOrNull(0)?.toIntOrNull() ?: 0) to (parts.getOrNull(1)?.toLongOrNull() ?: 0L)
    }

    suspend fun savePinTries(count: Int, at: Long) = context.store.edit { it[Keys.pinTries] = "$count,$at" }

    /** Whether squeezed programme pictures are stretched back to widescreen. */
    val stretchPictures: Flow<Boolean> = context.store.data.map { it[Keys.stretchPictures] ?: true }

    suspend fun saveStretchPictures(on: Boolean) = context.store.edit { it[Keys.stretchPictures] = on }

    /** Channels (ids) that need the PIN to play. */
    val lockedChannels: Flow<Set<String>> = context.store.data.map { p ->
        p[Keys.locked]?.split(',')?.filter { it.isNotBlank() }?.toSet().orEmpty()
    }

    suspend fun saveLockedChannels(ids: Set<String>) = context.store.edit { it[Keys.locked] = ids.joinToString(",") }

    suspend fun saveAutoFrameRate(on: Boolean) = context.store.edit { it[Keys.autoFrameRate] = on }

    suspend fun saveRewindStep(s: Int) = context.store.edit { it[Keys.rewindStep] = s }

    suspend fun saveRefreshHours(h: Int) = context.store.edit { it[Keys.refreshHours] = h }

    suspend fun saveServers(s: Servers) = context.store.edit { p ->
        p[Keys.dispatcharr] = s.dispatcharr
        if (s.companion.isNullOrBlank()) p.remove(Keys.companion) else p[Keys.companion] = s.companion
        p[Keys.useCompanion] = s.useCompanion && !s.companion.isNullOrBlank()
        p[Keys.source] = s.source.name
        if (s.guide.isNullOrBlank()) p.remove(Keys.guide) else p[Keys.guide] = s.guide
    }

    /** Removes the addresses (Simple mode's "Remove list"): Setup starts again. */
    suspend fun clearServers() = context.store.edit { p ->
        listOf(Keys.dispatcharr, Keys.companion, Keys.source, Keys.guide).forEach { p.remove(it) }
        p.remove(Keys.useCompanion)
    }

    suspend fun saveCredentials(c: Credentials?) = context.store.edit { p ->
        p.remove(Keys.plainPass)
        p.remove(Keys.pass)
        if (c == null) p.remove(Keys.user)
        else {
            p[Keys.user] = c.username
            // Never in the clear: without a working Keystore the password is simply not kept.
            SecretBox.seal(c.password)?.let { p[Keys.pass] = it }
        }
    }

    /** Re-saves a password an older version stored readable. */
    suspend fun encryptOldPassword() {
        val p = context.store.data.first()
        if (p[Keys.plainPass] != null) credentials.first()?.let { saveCredentials(it) }
    }

    @VisibleForTesting
    suspend fun savePlainPassword(c: Credentials) = context.store.edit { p ->
        p[Keys.user] = c.username
        p[Keys.plainPass] = c.password
        p.remove(Keys.pass)
    }

    @VisibleForTesting
    suspend fun storedValues(): List<String> = context.store.data.first().asMap().values.map { it.toString() }

    /** Back to a new install (the tests share one store). */
    @VisibleForTesting
    suspend fun clear() = context.store.edit { it.clear() }

    suspend fun saveLook(look: Look) = context.store.edit { p ->
        p[Keys.dark] = look.dark
        p[Keys.themeSystem] = look.system
        p[Keys.accent] = look.accent.name
    }


    /** The language picked in Settings: "" = automatic (the device's own). */
    fun setLanguageChoice(lang: String) {
        context.getSharedPreferences("locale", Context.MODE_PRIVATE).edit().putString("choice", lang).commit()
        languageFlow(context).value = lang
    }

    /** The language picked, as it changes: whoever shows text in it is made again. Null: never picked. */
    val language: Flow<String?> get() = languageFlow(context)

    companion object {
        /** Languages the app is translated into (codes); the pick in Settings is one of these or "". */
        val LANGUAGES = listOf("en", "pt")

        /** The language to show: the pick in Settings, else null (the TV's own). */
        fun language(context: Context): String? = languageChoice(context).ifEmpty { null }

        /** [base] in that language, for an activity to attach to. */
        fun localized(base: Context): Context {
            val lang = language(base) ?: return base
            val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) }
            return base.createConfigurationContext(config)
        }

        fun languageChoice(context: Context): String =
            context.getSharedPreferences("locale", Context.MODE_PRIVATE).getString("choice", null).orEmpty()

        @Volatile private var picked: MutableStateFlow<String?>? = null

        private fun languageFlow(context: Context): MutableStateFlow<String?> = picked ?: synchronized(this) {
            picked ?: MutableStateFlow(context.getSharedPreferences("locale", Context.MODE_PRIVATE).getString("choice", null)).also { picked = it }
        }
    }
}
