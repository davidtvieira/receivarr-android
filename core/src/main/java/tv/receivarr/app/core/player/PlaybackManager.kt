package tv.receivarr.app.core.player

import tv.receivarr.app.core.model.Credentials
import android.net.Uri
import androidx.media3.common.MediaMetadata
import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.util.EventLogger
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import tv.receivarr.core.BuildConfig
import tv.receivarr.core.R
import tv.receivarr.app.core.data.Parental
import tv.receivarr.app.core.data.SessionManager
import tv.receivarr.app.core.data.Toasts
import tv.receivarr.app.core.data.TvRepository
import tv.receivarr.app.core.data.UserRepository
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.model.StreamInfo
import tv.receivarr.app.core.util.HOUR_MS
import tv.receivarr.app.core.util.MINUTE_MS

/**
 * The one video player of the app (full screen, and later the mini player and
 * Home preview). Owns tuning rules: the stream-limit check, the gap after a
 * stop, retries with back-off, limit detection and the freeze watchdog.
 */
@OptIn(UnstableApi::class)
class PlaybackManager(
    private val context: Context,
    private val session: SessionManager,
    private val tv: TvRepository,
    private val user: UserRepository,
    private val toasts: Toasts,
    private val scope: CoroutineScope,
    private val parental: Parental,
    val factory: PlayerFactory,
) {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _muted = MutableStateFlow(false)
    /** This app silenced, the phone's volume and other apps left as they are. */
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val _decoded = MutableStateFlow<StreamInfo?>(null)
    /** What the player itself decoded: the fallback when the server's probe isn't available. */
    val decoded: StateFlow<StreamInfo?> = _decoded.asStateFlow()

    private val meter = FrameRateMeter()
    /** The frame rate measured from the picture (0: not yet known), for auto frame rate. */
    val frameRate: StateFlow<Double> get() = meter.fps

    private val _tracks = MutableStateFlow(TrackChoices())
    val tracks: StateFlow<TrackChoices> = _tracks.asStateFlow()

    private val _local = MutableStateFlow<LocalRewind?>(null)
    /** Local rewind on the live channel being watched; null when off, replaying or nothing yet. */
    val local: StateFlow<LocalRewind?> = _local.asStateFlow()

    private val pause = PauseLag()
    private val _behind = MutableStateFlow(0L)
    /** How far behind live the picture of the live channel is, with or without local rewind; 0 = live, or replaying. */
    val behind: StateFlow<Long> = _behind.asStateFlow()

    private val _keeps = MutableStateFlow(false)
    /** The live channel on is kept for local rewind, even before there is anything to go back to. */
    val keeps: StateFlow<Boolean> = _keeps.asStateFlow()

    private var exo: ExoPlayer? = null
    /** What the built player keeps behind the picture. */
    private var keepBehindMs = 0L
    private var holder: RewindHolder? = null
    private val edge = LiveEdge()
    /** Replaying: the wall-clock time where the open stream begins, and where the replay ends. */
    private var replayBase = 0L
    private var replayEnd = 0L
    /** Replaying: the picture asked for, until it is there. */
    private var wanted: Long? = null
    private var tuneJob: Job? = null
    private var watchJob: Job? = null
    private var lastStopAt = 0L
    /** This player's own stream connections open right now (not multiview's or recordings'). */
    private val openStreams = AtomicInteger(0)
    private var attempt = 0
    private var currentUrl: String? = null

    /** The ExoPlayer, created on first use with the configured start buffer. */
    val player: ExoPlayer
        get() = exo ?: buildPlayer().also { exo = it }

    private fun buildPlayer(): ExoPlayer = factory.newPlayer(meter, factory.localRewindMs.also { keepBehindMs = it }).apply {
        volume = level(true)
        addListener(listener)
        if (BuildConfig.DEBUG) addAnalyticsListener(EventLogger())
    }

    /** Told when another player takes over as the main one (phones: the card in the notifications). */
    var onPlayerReplaced: ((ExoPlayer) -> Unit)? = null

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            meter.reset()
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) {
                attempt = 0
                wanted = null
                _state.update { it.copy(status = PlayStatus.Playing) }
            }
            if (state == Player.STATE_ENDED) ended()
        }

        override fun onTracksChanged(tracks: Tracks) {
            _tracks.value = tracks.choices()
            _decoded.value = tracks.decoded()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(paused = !isPlaying && exo?.playWhenReady == false) }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "playback error", error)
            if (attempt == 0) probeThenRetry(error.errorCodeName) else retry(error.errorCodeName)
        }
    }

    /** The stream has nothing more: live, it broke; a rewind goes on, or is back at live; a programme is over and stays there. */
    private fun ended() {
        val s = _state.value
        val from = s.replayFrom ?: return retry("stream ended")
        if (!s.rewound) {
            exo?.playWhenReady = false
            return _state.update { it.copy(paused = true) }
        }
        // A rewind holds what the provider had when it was asked for: more has come since.
        val at = position()
        if (System.currentTimeMillis() - at > 2 * MINUTE_MS && at - from > MINUTE_MS) rewindTo(at) else tuneLive()
    }

    // --- Public actions ---------------------------------------------------------

    /** Tunes to [channel] live; at the account's stream limit it shows a red toast instead. */
    fun play(channel: Channel, order: List<Channel> = _state.value.order.ifEmpty { tv.data.value.channels }) {
        if (parental.needsPin(channel)) return parental.guard(channel) { play(channel, order) }
        val s = _state.value
        // The channel previewing on Home: keep the same stream, just start watching it.
        if (s.preview && s.channel?.id == channel.id && currentUrl != null) {
            player.volume = level(true)
            _state.value = s.copy(preview = false, order = order)
            recordWatch(channel)
            // The same decoder moves from Home's picture to the player's: on some boxes it then
            // keeps the sound but freezes the picture. Restarting only the video renderer (the
            // stream and sound keep going) makes it start fresh on the new surface.
            scope.launch {
                delay(600) // the player's surface is in place
                val p = exo ?: return@launch
                if (_state.value.channel?.id != channel.id || _state.value.preview) return@launch
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
                delay(120)
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false).build()
            }
            return
        }
        tune(channel, order, replayFrom = null)
    }

    /**
     * [ready], already playing [channel] from [url] (a Multiview screen), becomes the main player: no
     * reconnecting, the picture carries on. It keeps nothing behind it, so local rewind is back with
     * the next channel.
     */
    fun adopt(channel: Channel, url: String, ready: ExoPlayer) {
        endRecovery()
        tuneJob?.cancel()
        watchJob?.cancel()
        val old = exo
        old?.removeListener(listener)
        exo = ready
        ready.addListener(listener)
        currentUrl = url
        attempt = 0
        wanted = null
        keepBehindMs = 0
        holder = null
        _local.value = null
        _keeps.value = false
        atLive()
        meter.reset()
        rebuildOnStop = true
        val status = if (ready.playbackState == Player.STATE_READY) PlayStatus.Playing else PlayStatus.Connecting
        _state.value = PlaybackState(channel, status = status, order = _state.value.order)
        _tracks.value = ready.currentTracks.choices()
        _decoded.value = ready.currentTracks.decoded()
        onPlayerReplaced?.invoke(ready)
        old?.release()
        recordWatch(channel)
        startWatchdog()
    }

    /** Home's live preview: [channel] live and muted, until [stopPreview] or [play]. */
    fun preview(channel: Channel) {
        if (parental.isLocked(channel)) return // never previewed, locked or not yet unlocked
        // Something is really being watched (the player, minimised or not): never replace
        // it with a preview, so a preview can't open a second stream or cut the first.
        if (_state.value.let { it.channel != null && !it.preview }) return
        tune(channel, _state.value.order.ifEmpty { tv.data.value.channels }, replayFrom = null, preview = true)
    }

    /** Ends the preview, if one is on (never what's being watched). */
    fun stopPreview() {
        if (_state.value.preview) stop()
    }

    /**
     * The channel [by] places on in the list being watched, round from the last to the first. [skipLocked]:
     * past the ones that would ask for the PIN, for buttons that are outside the app.
     */
    fun zap(by: Int, skipLocked: Boolean = false) {
        val s = _state.value
        val order = s.order.ifEmpty { tv.data.value.channels }
        nextInOrder(order, s.channel?.id, by) { !skipLocked || !parental.needsPin(it) }?.let { play(it, order) }
    }

    /** Replays an ended programme from its start, or from [offsetMs] into it. */
    fun replay(channel: Channel, programme: Programme, offsetMs: Long = 0) {
        if (parental.needsPin(channel)) return parental.guard(channel) { replay(channel, programme, offsetMs) }
        tune(channel, _state.value.order, replayFrom = programme.start + offsetMs, replayEnd = programme.end)
    }

    /** Rewind: the channel from [at] (its catch-up), running on towards live. */
    fun rewindTo(at: Long) {
        val channel = _state.value.channel ?: return
        val l = _local.value
        val behind = System.currentTimeMillis() - at
        // Held here already: at once, without asking the provider.
        if (l != null && _state.value.replayFrom == null && behind <= l.keptMs) return seekBack(behind)
        if (behind <= 15_000) return stayLive()
        tune(channel, _state.value.order, replayFrom = at, replayEnd = System.currentTimeMillis() + 4 * HOUR_MS, rewound = true)
    }

    /** Back to the live stream of the current channel. */
    fun goLive() {
        val s = _state.value
        // Back in the local rewind: the newest picture is already here, no reconnect.
        if (s.replayFrom == null && _behind.value > 0) return skipToNewest()
        tuneLive()
    }

    /** Asked for live by the bar. Live already, there is nothing to open: dragging back and returning in one go never left it. */
    private fun stayLive() {
        val s = _state.value
        val there = s.replayFrom == null && (s.status is PlayStatus.Playing || s.status is PlayStatus.Connecting || s.status is PlayStatus.Reconnecting)
        when {
            !there -> tuneLive()
            s.paused || _behind.value > 0 -> skipToNewest()
        }
    }

    private fun tuneLive() {
        _state.value.channel?.let { tune(it, _state.value.order, replayFrom = null) }
    }

    /**
     * The Live button. Watching live, it jumps to the end of what is already downloaded (keeping
     * enough to play on without a wait), with no reconnect. From a rewind, or with no picture,
     * it opens the live stream.
     */
    fun skipToNewest() {
        val s = _state.value
        val p = exo
        if (p == null || s.replayFrom != null || s.status !is PlayStatus.Playing) return tuneLive()
        val keep = maxOf(factory.startBufferMs, 1_500) + 500
        // Back in the local rewind: to where live was being watched, however near that is.
        // Nothing kept: what has arrived may not reach live after a long pause, and then the stream is opened again.
        val lag = if (holder == null) pause.look(System.currentTimeMillis(), !p.playWhenReady) else 0
        if (lag > 0 && lag > p.bufferedPosition - keep - p.currentPosition + 2_000) return tuneLive()
        val behind = (_local.value?.lagMs ?: 0) > 0
        val target = p.bufferedPosition - if (behind) maxOf(_local.value?.marginMs ?: 0, 500) else keep.toLong()
        if (behind || target > p.currentPosition + 1_000) jump(p, target, behindMs = 0)
        if (lag > 0) atLive()
        if (!p.playWhenReady) togglePause()
    }

    /** Local rewind: to [backMs] behind live, within what is held. */
    private fun seekBack(backMs: Long) {
        val p = exo ?: return
        val l = _local.value ?: return
        if (backMs < 2_000) return skipToNewest()
        val oldest = (holder?.floorMs ?: 0) + SEEK_MARGIN_MS
        val newest = p.bufferedPosition - 500
        if (newest <= oldest) return
        val live = p.bufferedPosition - l.marginMs
        val target = (live - backMs).coerceIn(oldest, newest)
        jump(p, target, behindMs = live - target)
    }

    /** Moves the picture inside the buffer and says at once where that leaves the viewer. */
    private fun jump(p: ExoPlayer, to: Long, behindMs: Long) {
        p.seekTo(to)
        val h = holder ?: return
        edge.jumped(to, behindMs)
        _behind.value = edge.lagMs
        _local.value = LocalRewind(h.wantMs, (to - h.floorMs - SEEK_MARGIN_MS).coerceAtLeast(0), edge.lagMs, edge.marginMs)
    }

    /** The picture is live, whatever came before. */
    private fun atLive() {
        edge.reset()
        pause.reset()
        _behind.value = 0
    }

    /** What local rewind holds right now, and how far behind live the picture is. */
    private fun updateLocal() {
        val p = exo
        val h = holder
        val s = _state.value
        if (p == null || h == null || s.replayFrom != null || p.playbackState.let { it != Player.STATE_READY && it != Player.STATE_BUFFERING }) {
            _local.value = null
            // Local rewind off (or on, and nothing on screen yet).
            _behind.value = if (h == null && currentUrl != null && s.replayFrom == null && s.status is PlayStatus.Playing) pause.look(System.currentTimeMillis(), s.paused) else 0
            return
        }
        // Just after a jump the player says nothing is waiting ahead until it has caught up: no news.
        if (p.bufferedPosition - p.currentPosition < 100) return
        edge.look(p.currentPosition, p.bufferedPosition, !p.playWhenReady)
        _behind.value = edge.lagMs
        _local.value = LocalRewind(h.wantMs, (p.currentPosition - h.floorMs - SEEK_MARGIN_MS).coerceAtLeast(0), edge.lagMs, edge.marginMs)
    }

    /** OK or a finger lifted at [at] on the rewind bar, whose end was [now]: from what is held here where it reaches, else catch-up. */
    fun seekBar(at: Long, now: Long) {
        val held = _local.value?.takeIf { it.keptMs > 0 && _state.value.replayFrom == null }
        when {
            held != null && now - at <= held.keptMs + 5_000 -> seekBack(now - at)
            canCatchUp() -> rewindTo(at)
            held != null -> seekBack(held.keptMs)
        }
    }

    /** There is something to go back in: local rewind, or the channel's catch-up. */
    val canRewind get() = _keeps.value || (canCatchUp() && (_state.value.replayFrom != null || session.config.value.rewindHours > 0))

    /** The provider keeps an archive of the channel being watched. */
    private fun canCatchUp() = session.config.value.catchup && (_state.value.channel?.archiveDays ?: 0) > 0

    /** Wall-clock time of the picture on screen: live = now, replay = its start + played time. */
    fun position(): Long =
        if (_state.value.replayFrom != null) wanted ?: (replayBase + (exo?.currentPosition ?: 0))
        else System.currentTimeMillis() - _behind.value

    /** Rewind (negative) or forward by [deltaMs] from the picture on screen; reaching now goes live. */
    fun skip(deltaMs: Long) {
        val l = _local.value
        if (l != null && _state.value.replayFrom == null) {
            when (val plan = skipPlan(deltaMs, l, canCatchUp())) {
                Skip.ToLive -> skipToNewest()
                Skip.Stay -> Unit
                is Skip.Held -> seekBack(plan.backMs)
                is Skip.CatchUp -> catchUpFrom(plan.backMs)
            }
            return
        }
        if (_state.value.replayFrom == null) {
            // Live with nothing held here: never open the stream again for a press that leads nowhere.
            val behind = _behind.value
            val p = exo
            when {
                // Behind after a pause: on through what has arrived meanwhile.
                deltaMs in 1 until behind && p != null && p.currentPosition + deltaMs < p.bufferedPosition - 500 -> {
                    p.seekTo(p.currentPosition + deltaMs)
                    pause.caughtUp(deltaMs)
                    updateLocal()
                }
                deltaMs in 1 until behind && canCatchUp() -> catchUpFrom(behind - deltaMs)
                deltaMs > 0 -> skipToNewest()
                canCatchUp() -> catchUpFrom(behind - deltaMs)
            }
            return
        }
        val target = position() + deltaMs
        if (target >= System.currentTimeMillis() - 15_000) goLive() else rewindTo(target)
    }

    /** From live to the archive, which doesn't have the very last seconds: a short step goes a little further. */
    private fun catchUpFrom(backMs: Long) = rewindTo(System.currentTimeMillis() - backMs.coerceAtLeast(ARCHIVE_LAG_MS))

    fun togglePause() {
        val p = exo ?: return
        val s = _state.value
        // Play on a programme that is over: from its start again.
        if (p.playbackState == Player.STATE_ENDED && s.channel != null && s.replayFrom != null) {
            return tune(s.channel, s.order, s.replayFrom, replayEnd)
        }
        p.playWhenReady = !p.playWhenReady
        _state.update { it.copy(paused = !p.playWhenReady) }
        updateLocal()
    }

    /** Plays [track] instead of the others of its type (turns subtitles on for a text track). */
    fun selectTrack(track: TrackOption) {
        val p = exo ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(track.type, false)
            .setOverrideForType(TrackSelectionOverride(track.group, track.index))
            .build()
    }

    fun subtitlesOff() {
        val p = exo ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    /** Retry button on the error card: a replay goes on from the picture reached. */
    fun retryNow() {
        val s = _state.value
        s.channel?.let { tune(it, s.order, s.replayFrom?.let { position() }, replayEnd, rewound = s.rewound) }
    }

    fun stop() {
        endRecovery()
        tuneJob?.cancel()
        watchJob?.cancel()
        exo?.stop()
        exo?.clearMediaItems()
        lastStopAt = System.currentTimeMillis()
        currentUrl = null
        _state.value = PlaybackState(order = _state.value.order)
        holder = null
        _local.value = null
        atLive()
        _keeps.value = false
        if (rebuildOnStop) {
            rebuildOnStop = false
            exo?.release()
            exo = null
        }
    }

    /** Multiview applies it to its screens: see [Multiview.setMuted]. */
    fun setMuted(on: Boolean) {
        _muted.value = on
    }

    private var away = false
    private var hideJob: Job? = null
    private var returnJob: Job? = null

    private val _recovering = MutableStateFlow(false)
    /** The viewer is back in the app and the picture isn't there yet. */
    val recovering: StateFlow<Boolean> = _recovering.asStateFlow()

    /**
     * Nobody sees the picture any more: it carries on as sound. For a minute the picture is kept going,
     * so that a short look at something else costs nothing; then it isn't decoded any more.
     */
    fun leaveScreen() {
        val p = exo ?: return
        away = true
        endRecovery()
        giveWay(p, true)
        hideJob?.cancel()
        hideJob = scope.launch {
            delay(KEEP_PICTURE_MS)
            exo?.let { showPicture(it, false) }
        }
    }

    /** Seen again: the picture is back at once, or after a new start of its decoder; if none comes the stream is opened again. */
    fun backOnScreen() {
        if (!away) return
        away = false
        hideJob?.cancel()
        val p = exo ?: return
        showPicture(p, true)
        giveWay(p, false)
        val s = _state.value
        if (s.channel == null || s.paused || p.currentTracks.groups.none { it.type == C.TRACK_TYPE_VIDEO }) return
        val back = PictureReturn(p.picturesShown())
        _recovering.value = true
        returnJob = scope.launch {
            while (_state.value.status !is PlayStatus.Failed) {
                delay(RETURN_LOOK_MS)
                val now = exo ?: break
                when (back.look(now.picturesShown(), now.isPlaying, RETURN_LOOK_MS)) {
                    PictureReturn.Step.WAIT -> if (_state.value.paused) break
                    PictureReturn.Step.THERE -> break
                    PictureReturn.Step.RESTART -> {
                        attempt = 0
                        retry("no picture after coming back")
                    }
                }
            }
            _recovering.value = false
        }
    }

    private fun endRecovery() {
        returnJob?.cancel()
        _recovering.value = false
    }

    private fun showPicture(p: ExoPlayer, on: Boolean) {
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !on).build()
    }

    /** Heard without being seen, it gives way to a call or to another app's sound. */
    private fun giveWay(p: ExoPlayer, on: Boolean) =
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), on)

    private fun ExoPlayer.picturesShown(): Int = videoDecoderCounters?.run { ensureUpdated(); renderedOutputBufferCount } ?: 0

    /** The volume of a screen that is [heard] or not. */
    fun level(heard: Boolean): Float = if (heard && !_muted.value) 1f else 0f

    /** A player setting changed: the main player is built again, once this stream stops or with the next channel. */
    fun rebuildPlayer() {
        if (_state.value.channel != null) {
            rebuildOnStop = true
            return
        }
        exo?.release()
        exo = null
    }

    /** The local rewind setting changed: what is being watched live starts again with it. */
    fun localRewindChanged() {
        rebuildPlayer()
        val s = _state.value
        if (s.channel != null && s.replayFrom == null && !s.preview && !s.paused && s.status is PlayStatus.Playing) tuneLive()
    }

    private var rebuildOnStop = false

    /** Between two channels: a player built with the settings as they are now takes over. */
    private fun rebuildNow() {
        val old = exo ?: return
        // Only heard (the app is away): kept as it is until the picture is back.
        if (C.TRACK_TYPE_VIDEO in old.trackSelectionParameters.disabledTrackTypes) return
        rebuildOnStop = false
        old.removeListener(listener)
        val new = buildPlayer().also { exo = it }
        onPlayerReplaced?.invoke(new)
        old.release()
    }

    fun release() {
        stop()
        exo?.release()
        exo = null
    }

    // --- Tuning -------------------------------------------------------------------

    private fun tune(
        channel: Channel,
        order: List<Channel>,
        replayFrom: Long?,
        replayEnd: Long = 0,
        preview: Boolean = false,
        rewound: Boolean = false,
    ) {
        endRecovery()
        tuneJob?.cancel()
        tuneJob = scope.launch {
            val c = session.credentials ?: return@launch
            val wasPlaying = currentUrl != null
            if (wasPlaying) exo?.stop()
            if (rebuildOnStop) rebuildNow()
            wanted = replayFrom
            this@PlaybackManager.replayEnd = replayEnd
            _keeps.value = replayFrom == null && exo.let { if (it == null) factory.localRewindMs else keepBehindMs } > 0
            _state.value = PlaybackState(channel, replayFrom, rewound, PlayStatus.Connecting, order = order, preview = preview)
            _local.value = null
            atLive()
            player.volume = level(!preview)
            // One stream at a time: wait until the previous one's connection has really closed
            // (e.g. moving from one Home preview to the next), at most 5 s...
            if (openStreams.get() > 0) {
                withTimeoutOrNull(5_000) { while (openStreams.get() > 0) delay(50) }
                lastStopAt = System.currentTimeMillis()
            } else if (wasPlaying) {
                lastStopAt = System.currentTimeMillis()
            }
            // ...then Dispatcharr's ~3 s to free its slot, and only then check the limit and connect.
            val wait = 3_000 - (System.currentTimeMillis() - lastStopAt)
            if (wait > 0) delay(wait)
            if (!withinLimit(quiet = preview, ours = if (wasPlaying) 1 else 0)) {
                _state.value = PlaybackState(order = order)
                currentUrl = null
                return@launch
            }

            attempt = 0
            if (replayFrom != null) startReplay(c, channel, replayFrom) else start(session.source.liveUrl(c, channel.id))
            if (!preview) recordWatch(channel)
            startWatchdog()
        }
    }

    /** Opens the catch-up of [channel] at [from]. It starts on whole minutes: at the minute, then the extra seconds are skipped. */
    private fun startReplay(c: Credentials, channel: Channel, from: Long) {
        replayBase = from - from % MINUTE_MS
        wanted = from
        val minutes = ((replayEnd - replayBase + MINUTE_MS - 1) / MINUTE_MS).toInt().coerceAtLeast(1)
        start(session.source.timeshiftUrl(c, channel.id, UTC_START.format(Instant.ofEpochMilli(replayBase)), minutes))
        if (from > replayBase) exo?.seekTo(from - replayBase)
    }

    private fun start(url: String) {
        currentUrl = url
        meter.reset()
        // What Android's player card says (phones).
        val about = _state.value.channel?.let { ch ->
            MediaMetadata.Builder().setTitle(ch.name).setArtworkUri(ch.icon?.let(Uri::parse)).build()
        } ?: MediaMetadata.EMPTY
        val live = _state.value.replayFrom == null
        val p = player // built here if need be, which says how much it keeps
        holder = if (live && keepBehindMs > 0) RewindHolder(keepBehindMs, rewindBudgetBytes()) else null
        atLive()
        _local.value = null
        p.setMediaSource(factory.mediaSource(url, openStreams, live = live, about = about, rewind = holder))
        // Another channel from Android's player card, long after the screen was left: only its sound.
        if (away && hideJob?.isActive != true) showPicture(player, false)
        player.playWhenReady = true
        player.prepare()
    }

    /**
     * For opening the player: false (with the red limit toast) when the account is already at
     * its stream limit, so the caller doesn't open the player at all.
     */
    suspend fun hasFreeSlot(): Boolean = withinLimit()

    /** Before opening anything: at the account's limit, say so and open nothing. */
    private suspend fun withinLimit(quiet: Boolean = false, ours: Int = if (currentUrl != null) 1 else 0): Boolean {
        val acc = session.refreshAccount() ?: return true
        // Live recordings count against the limit too.
        val inUse = session.streamsInUse(acc) - ours
        if (acc.maxConnections > 0 && inUse >= acc.maxConnections) {
            if (!quiet) toasts.error(R.string.player_limit, inUse, acc.maxConnections)
            return false
        }
        return true
    }

    /** First failure: ask the address directly to tell a stream limit from a glitch. */
    private fun probeThenRetry(reason: String) {
        val url = currentUrl ?: return
        scope.launch {
            val verdict = limitRefusal(url, session.account.value?.maxConnections)
            // Just after a switch the previous stream may still hold the slot: keep trying for ~10 s.
            val justSwitched = System.currentTimeMillis() - lastStopAt < 12_000
            when {
                // Another channel by now.
                currentUrl != url -> Unit
                verdict != null && justSwitched -> {
                    delay(2_000)
                    if (currentUrl == url) probeThenRetry(reason)
                }
                verdict != null -> fail(verdict, reason, final = true)
                else -> retry(reason)
            }
        }
    }

    private fun retry(reason: String) {
        val url = currentUrl ?: return
        if (attempt >= MAX_RETRIES) {
            fail(Toasts.Text(R.string.player_failed), reason, final = false)
            return
        }
        attempt++
        val n = attempt
        // A replay goes on from the picture reached, not from its start.
        val at = _state.value.replayFrom?.let { position() }
        wanted = at
        _state.update { it.copy(status = PlayStatus.Reconnecting(n, MAX_RETRIES)) }
        tuneJob = scope.launch {
            delay(1_000L shl (n - 1)) // 1, 2, 4 s
            val c = session.credentials
            val channel = _state.value.channel
            if (at != null && c != null && channel != null) startReplay(c, channel, at) else start(url)
        }
    }

    private fun fail(message: Toasts.Text, reason: String?, final: Boolean) {
        watchJob?.cancel()
        exo?.stop()
        lastStopAt = System.currentTimeMillis()
        _state.update { it.copy(status = PlayStatus.Failed(message, reason, final)) }
    }

    /** A picture that hasn't moved for 10 s restarts the stream; also polls the stream count. */
    private fun startWatchdog() {
        watchJob?.cancel()
        watchJob = scope.launch {
            var lastPos = -1L
            var stuckSince = System.currentTimeMillis()
            var lastAccountPoll = System.currentTimeMillis()
            while (isActive) {
                delay(1_000)
                updateLocal()
                val p = exo ?: break
                val now = System.currentTimeMillis()
                if (now - lastAccountPoll > 15_000) {
                    lastAccountPoll = now
                    launch { session.refreshAccount() }
                }
                if (!p.playWhenReady || p.playbackState == Player.STATE_ENDED || _state.value.status !is PlayStatus.Playing) {
                    stuckSince = now
                    continue
                }
                val pos = p.currentPosition
                if (pos != lastPos) {
                    lastPos = pos
                    stuckSince = now
                } else if (now - stuckSince > 10_000) {
                    stuckSince = now
                    attempt = 0
                    retry("frozen picture")
                }
            }
        }
    }

    /** Remembers the channel, for Recently watched and Home. */
    private fun recordWatch(channel: Channel) {
        val programme = tv.data.value.onNow(channel, System.currentTimeMillis())
        user.recordChannelOpened(channel.id, programme?.start)
    }

    private companion object {
        const val TAG = "Playback"
        const val MAX_RETRIES = 3
        /** Out of sight, the picture is kept going this long. */
        const val KEEP_PICTURE_MS = 60_000L
        const val RETURN_LOOK_MS = 100L
        /** A jump stays this far from the oldest picture held, where a whole one may not start. */
        const val SEEK_MARGIN_MS = 3_000L
        /** The nearest to live that catch-up is asked for. */
        const val ARCHIVE_LAG_MS = 20_000L
        val UTC_START: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm").withZone(ZoneOffset.UTC)
    }
}
