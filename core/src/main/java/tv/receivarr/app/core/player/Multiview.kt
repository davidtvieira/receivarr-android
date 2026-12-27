package tv.receivarr.app.core.player

import tv.receivarr.core.R
import tv.receivarr.app.core.data.Toasts
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import androidx.media3.common.PlaybackException
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import tv.receivarr.app.core.data.Parental
import tv.receivarr.app.core.data.SessionManager
import tv.receivarr.app.core.model.Channel

/** Multiview layouts, as on the web: one picture, picture-in-picture, two side by side, two stacked, 2×2. */
enum class MvLayout(val screens: Int) { SINGLE(1), PIP(2), ROW(2), COLUMN(2), GRID(4) }

data class MultiviewState(
    val layout: MvLayout = MvLayout.SINGLE,
    /** Channels on screens 1..n (screen 0 is the main player); null = still empty. */
    val extras: List<Channel?> = emptyList(),
    /** The screen being heard and steered (Up/Down zap it, the channel list fills it). */
    val active: Int = 0,
    /** Which screen is shown in each place of the layout (place 0 is the main one). */
    val places: List<Int> = emptyList(),
    /** Picture-in-picture: the small window's corner (0 top left, 1 top right, 2 bottom left, 3 bottom right). */
    val corner: Int = 3,
) {
    /** The channel on the screen being heard ([main] is the main player's); null when it is empty. */
    fun heard(main: Channel?): Channel? = if (active == 0) main else extras.getOrNull(active - 1)

    fun screenAt(place: Int): Int = places.getOrElse(place) { place }

    /** The places for screens 0..[last], keeping where they already were. */
    fun placesFor(last: Int): List<Int> {
        val kept = places.filter { it <= last }
        return kept + (0..last).filter { it !in kept }
    }

    /** [screen] and the one in the main place trade places; pictures move, streams carry on. */
    fun swapped(screen: Int): MultiviewState {
        val now = placesFor(extras.size).toMutableList()
        val at = now.indexOf(screen)
        if (at <= 0) return this
        now[at] = now[0]
        now[0] = screen
        return copy(places = now)
    }
}

/**
 * Multiview on the full-screen player. Screen 0 stays the main [PlaybackManager] player (its
 * retries, rewind, banner); screens 1..n are extra live players, muted unless active. How many
 * screens fit comes from the account's stream limit.
 */
class Multiview(
    private val playback: PlaybackManager, private val session: SessionManager, private val parental: Parental,
    private val toasts: Toasts, private val scope: CoroutineScope,
) {

    private val _state = MutableStateFlow(MultiviewState())
    val state: StateFlow<MultiviewState> = _state.asStateFlow()

    private val players = mutableMapOf<Int, ExoPlayer>()
    private val keepers = mutableMapOf<Int, Keeper>()

    /**
     * Keeps an extra screen going, as [PlaybackManager] does the main one: a stream that ends, fails or freezes
     * is opened again after 1, 2 and 4 s. Then the viewer is told, and it goes on trying now and then.
     */
    private inner class Keeper(private val channel: Channel, private val url: String, private val p: ExoPlayer) : Player.Listener {
        private var tries = 0
        private var ready = false
        private var again: Job? = null
        private val watch = scope.launch {
            var last = -1L
            var since = 0L
            while (isActive) {
                delay(1_000)
                val now = System.currentTimeMillis()
                val at = p.currentPosition
                if (!ready || heardBefore != null || at != last) {
                    last = at
                    since = now
                } else if (now - since > FROZEN_MS) retry()
            }
        }

        fun start() {
            p.addListener(this)
            open()
        }

        @OptIn(UnstableApi::class)
        private fun open() {
            p.setMediaSource(playback.factory.mediaSource(url, live = true))
            p.prepare()
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                ready = true
                tries = 0
            }
            if (state == Player.STATE_ENDED) retry()
        }

        override fun onPlayerError(error: PlaybackException) = retry()

        private fun retry() {
            // In the background they are stopped on purpose; [resume] opens them again.
            if (heardBefore != null || again?.isActive == true) return
            ready = false
            if (tries == RETRIES) toasts.error(R.string.toast_reason, channel.name, Toasts.Text(R.string.player_failed))
            val wait = if (tries < RETRIES) 1_000L shl tries else LATER_MS
            tries++
            again = scope.launch {
                delay(wait)
                if (heardBefore == null) open()
            }
        }

        fun stop() {
            watch.cancel()
            again?.cancel()
            p.removeListener(this)
        }
    }

    private fun release(screen: Int) {
        keepers.remove(screen)?.stop()
        players.remove(screen)?.release()
    }

    /**
     * Screens allowed, as on the web: the account's streams less those its live recordings hold
     * (at least one); 4 when it has no limit (or a playlist that doesn't say); 1 until it is known.
     */
    val maxScreens: Int get() {
        val account = session.account.value ?: return 1
        if (account.maxConnections <= 0) return MvLayout.GRID.screens
        return (account.maxConnections - session.recordingStreams()).coerceAtLeast(1)
    }

    /** The layouts offered: two screens need two streams; the grid, three. */
    val layouts: List<MvLayout> get() {
        val max = maxScreens
        return MvLayout.entries.filter { it == MvLayout.SINGLE || max >= if (it == MvLayout.GRID) 3 else 2 }
    }

    fun player(screen: Int): Player? = if (screen == 0) playback.player else players[screen]

    fun setLayout(layout: MvLayout) {
        if (layout !in layouts) return
        // The grid on three streams has three screens.
        val keep = minOf(layout.screens, maxScreens) - 1
        // Screens that no longer fit stop now.
        players.keys.filter { it > keep }.forEach(::release)
        _state.update { s ->
            val extras = List(keep) { s.extras.getOrNull(it) }
            val firstEmpty = extras.indexOfFirst { it == null }
            s.copy(layout = layout, extras = extras, places = s.placesFor(keep), active = if (firstEmpty >= 0) firstEmpty + 1 else 0)
        }
        applyVolumes()
    }

    /** Puts [channel] on [screen] (≥ 1), replacing what was there. */
    @OptIn(UnstableApi::class)
    fun place(screen: Int, channel: Channel) {
        if (screen < 1 || screen > _state.value.extras.size) return
        if (parental.needsPin(channel)) return parental.guard(channel) { place(screen, channel) }
        val c = session.credentials ?: return
        val p = players.getOrPut(screen) { playback.factory.newPlayer() }
        keepers.remove(screen)?.stop()
        keepers[screen] = Keeper(channel, session.source.liveUrl(c, channel.id), p).also { it.start() }
        p.playWhenReady = true
        _state.update { s -> s.copy(extras = s.extras.toMutableList().also { if (screen - 1 < it.size) it[screen - 1] = channel }) }
        applyVolumes()
    }

    /** Next / previous channel on [screen] (≥ 1), in [order]. */
    fun zap(screen: Int, order: List<Channel>, delta: Int) {
        if (order.isEmpty()) return
        val now = _state.value.extras.getOrNull(screen - 1)
        val i = order.indexOfFirst { it.id == now?.id }
        place(screen, order[((i + delta) % order.size + order.size) % order.size])
    }

    fun setActive(screen: Int) {
        _state.update { it.copy(active = screen.coerceIn(0, it.extras.size)) }
        applyVolumes()
    }

    /** The screen in the place [delta] along from the one being heard. */
    fun step(delta: Int) {
        val s = _state.value
        val places = s.placesFor(s.extras.size)
        setActive(places[(places.indexOf(s.active) + delta).coerceIn(0, places.lastIndex)])
    }

    fun swap(screen: Int) { _state.update { it.swapped(screen) } }

    fun setCorner(corner: Int) { _state.update { it.copy(corner = corner.mod(4)) } }

    /** Round the corners, clockwise. */
    fun moveCorner() = setCorner(when (_state.value.corner) { 0 -> 1; 1 -> 3; 3 -> 2; else -> 0 })

    /**
     * The X on a screen. With two, the other one's channel goes on alone as a single picture (its player
     * becoming the main one if it was on the extra screen); in the grid, that screen is just emptied.
     */
    fun closeScreen(screen: Int) {
        val s = _state.value
        if (s.layout.screens > 2) return remove(screen)
        val other = s.extras.firstOrNull()
        if (screen == 0 && other != null) {
            val c = session.credentials
            val p = players[1]
            if (c != null && p != null && p.playbackState != Player.STATE_IDLE) {
                keepers.remove(1)?.stop()
                players.remove(1)
                playback.adopt(other, session.source.liveUrl(c, other.id), p)
            } else {
                playback.play(other, playback.state.value.order)
            }
        }
        setLayout(MvLayout.SINGLE)
    }

    /** Stops what plays on [screen] (≥ 1), leaving it empty. */
    fun remove(screen: Int) {
        release(screen)
        _state.update { s ->
            s.copy(extras = s.extras.mapIndexed { i, ch -> if (i == screen - 1) null else ch }, active = if (s.active == screen) 0 else s.active)
        }
        applyVolumes()
    }

    /** Mutes this app only, or lets it be heard again. */
    fun setMuted(on: Boolean) {
        playback.setMuted(on)
        applyVolumes()
    }

    /** Only the active screen is heard. */
    private fun applyVolumes() {
        val active = _state.value.active
        playback.player.volume = playback.level(active == 0)
        players.forEach { (i, p) -> p.volume = playback.level(i == active) }
    }

    /** The screen heard before [suspend]. */
    private var heardBefore: Int? = null

    /** In the background: the other screens let go of their streams, and the main one is heard. */
    fun suspend() {
        if (players.isEmpty() || heardBefore != null) return
        heardBefore = _state.value.active
        players.values.forEach { it.stop() }
        setActive(0)
    }

    /** Back in sight: the other screens pick up live, and the same one is heard. */
    fun resume() {
        val heard = heardBefore ?: return
        heardBefore = null
        players.values.forEach { it.seekToDefaultPosition(); it.prepare() }
        setActive(heard)
    }

    /** Back to a single picture (leaving the player, or Single picked). */
    fun close() {
        players.keys.toList().forEach(::release)
        heardBefore = null
        _state.value = MultiviewState()
        playback.player.volume = playback.level(true)
    }

    private companion object {
        const val RETRIES = 3
        const val LATER_MS = 15_000L
        const val FROZEN_MS = 10_000L
    }
}
