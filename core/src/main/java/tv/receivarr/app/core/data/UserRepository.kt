package tv.receivarr.app.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.Profile
import tv.receivarr.app.core.companion.CompanionClient

/**
 * The signed-in viewer's own data: favourites and watch history. With a companion server
 * they follow the viewer to every device, and so do some of [DeviceSettings]: see [SyncedSettings].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UserRepository(private val store: UserStore, private val settings: DeviceSettings, private val scope: CoroutineScope) {

    private val user = MutableStateFlow<String?>(null)
    private var companion: CompanionClient? = null
    private var credentials: Credentials? = null

    val data: StateFlow<UserData> = user
        .flatMapLatest { u -> if (u == null) flowOf(UserData()) else store.data(u) }
        .stateIn(scope, SharingStarted.Eagerly, UserData())

    val profile: Profile get() = data.value.profile

    /** [c]'s data as this device has it, there when this returns: for opening the app before any server has answered. */
    suspend fun openSaved(c: Credentials) {
        user.value = c.username
        val saved = store.data(c.username).first()
        withTimeoutOrNull(1_000) { data.first { it == saved } }
    }

    /** Switches to [c]'s data and, with a companion server, takes over the synced settings. */
    suspend fun open(c: Credentials, companion: CompanionClient?) {
        sending?.cancel()
        credentials = c
        this.companion = companion
        user.value = c.username
        if (companion == null) return
        sync(pull = true)
        // From here on every change goes to the server, a moment after the last one.
        sending = scope.launch {
            combine(store.data(c.username), settings.synced) { d, s -> SyncedSettings.of(d, d.agreed.keys) + s }
                .distinctUntilChanged().drop(1).collectLatest {
                    delay(SEND_DELAY_MS)
                    // On its own: a change made meanwhile must not cut a request in half.
                    scope.launch { sync(pull = false) }
                }
        }
    }

    fun close() {
        sending?.cancel()
        user.value = null
        companion = null
        credentials = null
    }

    /** The app is in front again: what changed on another device meanwhile, asked at most once a minute. */
    fun refresh() {
        if (user.value == null || System.currentTimeMillis() - syncedAt < 60_000) return
        scope.launch { sync(pull = true) }
    }

    private var sending: Job? = null
    private var syncedAt = 0L
    private val oneAtATime = Mutex()

    /**
     * Sends what was changed here since the server last answered (also while it was out of reach) and
     * takes over the rest from it. Without [pull], only when there is something to send.
     */
    private suspend fun sync(pull: Boolean) = oneAtATime.withLock {
        val c = credentials ?: return@withLock
        val server = companion ?: return@withLock
        val name = c.username
        val had = store.data(name).first()
        // Another viewer's settings are on this device: this one's come from the server, or start as they are.
        val agreed = if (settings.syncedOf() == name) had.agreed else had.agreed - SyncedSettings.OF_DEVICE
        suspend fun snapshot() = SyncedSettings.of(store.data(name).first(), agreed.keys) + settings.synced.first()
        val before = snapshot()
        val changed = SyncedSettings.changes(before, agreed)
        if (!pull && changed.none && agreed.keys.containsAll(before.keys)) return@withLock
        syncedAt = System.currentTimeMillis()
        try {
            var remote = server.profile(c, changed.set, changed.add) ?: return@withLock
            val missing = before - remote.keys
            if (missing.isNotEmpty()) remote = server.profile(c, missing) ?: remote
            if (user.value != name) return@withLock
            // Changed again while it was away: left as it is here, for the next time.
            val now = snapshot()
            val take = remote.filter { (k, v) -> now[k] == before[k] && v != before[k] }
            store.update(name) { SyncedSettings.into(it, take).copy(agreed = remote) }
            settings.takeSynced(name, take)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Kept here, and sent the next time.
        }
    }

    // --- Profile (synced) ------------------------------------------------------

    /** Returns true when the channel is now a favourite. */
    fun toggleFavourite(channelId: String): Boolean {
        val add = channelId !in profile.favs
        setProfile { p -> p.copy(favs = if (add) p.favs + channelId else p.favs - channelId) }
        return add
    }

    fun setFavouriteCategories(cats: List<String>) = setProfile { it.copy(favCats = cats) }

    private fun setProfile(change: (Profile) -> Profile) = local { it.copy(profile = change(it.profile)) }

    // --- History (synced), picture size (this device only) -----------------------

    /** A channel was opened: it goes first in Recently watched. */
    fun recordChannelOpened(channelId: String, programmeStart: Long?) = local { d ->
        d.copy(
            recents = (listOf(channelId) + d.recents.filter { it != channelId }).take(12),
            lastWatched = LastWatched(channelId, programmeStart),
        )
    }

    fun setPictureSize(size: PictureSize) = local { it.copy(pictureSize = size) }

    fun clearHistory() = local { it.copy(recents = emptyList(), lastWatched = null) }

    private fun local(change: (UserData) -> UserData) {
        val u = user.value ?: return
        scope.launch { store.update(u, change) }
    }

    private companion object { const val SEND_DELAY_MS = 1_000L }
}
