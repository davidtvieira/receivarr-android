package tv.receivarr.app.ui.player

import tv.receivarr.app.core.player.next
import tv.receivarr.app.core.player.RecordingToPlay
import tv.receivarr.core.R as CoreR
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.ui.components.ErrorCard
import tv.receivarr.app.ui.components.Spinner
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion

private const val OVERLAY_MS = 5_000L
private const val SEEK_MS = 10_000L
/** Held Left/Right: each repeat jumps this far instead. */
private const val SEEK_HELD_MS = 60_000L

/**
 * The recordings player: its own page and its own player, so a recording is never taken for a
 * live channel (no channel zapping, no Live pill, no rewind to live). It plays a file with a
 * beginning and an end: OK pauses and resumes, Left/Right jump back and forward (further when
 * held), Up/Down show the bar, Back closes. A recording uses no stream of the account.
 */
@OptIn(UnstableApi::class)
@Composable
fun RecordingPlayerScreen(rec: RecordingToPlay, onClose: () -> Unit) {
    val container = appContainer
    val userData by container.user.data.collectAsState()
    val player = remember {
        // Whatever was on (Home's live preview) stops: one video at a time.
        container.playback.stop()
        container.playback.factory.newPlayer()
    }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var ended by remember { mutableStateOf(false) }
    var overlayAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var overlay by remember { mutableStateOf(true) }
    // As in the live player: OK shows the bar, OK again (or Down) its buttons.
    var controls by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    val playButton = remember { FocusRequester() }

    fun start(at: Long = 0L) {
        error = null
        loading = true
        ended = false
        player.setMediaSource(container.playback.factory.mediaSource(rec.url))
        player.prepare()
        if (at > 0) player.seekTo(at)
        player.playWhenReady = true
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                loading = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) { duration = player.duration.coerceAtLeast(0); attempt = 0 }
                if (state == Player.STATE_ENDED) { ended = true; overlay = true }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying || player.playWhenReady }
            override fun onPlayerError(e: PlaybackException) {
                loading = false
                error = e.errorCodeName
                overlay = true
            }
        }
        player.addListener(listener)
        start()
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // The clock: position every half second; the bar hides OVERLAY_MS after the last key (not while paused).
    LaunchedEffect(Unit) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            if (player.duration > 0) duration = player.duration
            val idle = System.currentTimeMillis() - overlayAt
            if (controls && idle > CONTROLS_MS) { controls = false; overlay = false; runCatching { focus.requestFocus() } }
            if (!controls && overlay && player.playWhenReady && error == null && !ended && idle > OVERLAY_MS) overlay = false
            delay(500)
        }
    }

    fun poke() { overlay = true; overlayAt = System.currentTimeMillis() }
    fun seekBy(delta: Long) {
        val d = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val to = (player.currentPosition + delta).coerceIn(0, (d - 1_000).coerceAtLeast(0))
        if (ended) { ended = false; player.playWhenReady = true }
        player.seekTo(to)
        position = to
        poke()
    }
    fun togglePause() {
        if (ended) { player.seekTo(0); ended = false; player.playWhenReady = true }
        else player.playWhenReady = !player.playWhenReady
        playing = player.playWhenReady
        poke()
    }

    // Leaving the app (Home button, another app): pause, so it doesn't play on unseen.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.playWhenReady = false; playing = false; overlay = true }

    // Back steps out: buttons → bar → picture → leave.
    BackHandler {
        when {
            controls -> { controls = false; poke(); runCatching { focus.requestFocus() } }
            overlay && !ended -> overlay = false
            else -> onClose()
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(
        Modifier.fillMaxSize().background(Theme.colors.bg)
            .focusRequester(focus)
            .onPreviewKeyEvent { e ->
                if (error != null) return@onPreviewKeyEvent false // the error card's buttons take the keys
                overlayAt = System.currentTimeMillis() // any key keeps the bar and buttons up
                // Buttons open: the arrows and OK move between them and press them; media keys still work.
                if (controls && e.key !in MEDIA) return@onPreviewKeyEvent false
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent e.key in HANDLED
                val held = e.nativeKeyEvent.repeatCount > 0
                when (e.key) {
                    // OK: picture → bar → buttons (as in the live player).
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> if (overlay) controls = true else poke()
                    Key.DirectionDown -> if (overlay) controls = true else poke()
                    Key.MediaPlayPause, Key.Spacebar -> togglePause()
                    Key.MediaPlay -> { player.playWhenReady = true; playing = true; poke() }
                    Key.MediaPause -> { player.playWhenReady = false; playing = false; poke() }
                    Key.DirectionLeft, Key.MediaRewind -> seekBy(-(if (held) SEEK_HELD_MS else SEEK_MS))
                    Key.DirectionRight, Key.MediaFastForward -> seekBy(if (held) SEEK_HELD_MS else SEEK_MS)
                    Key.DirectionUp -> poke()
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .focusable(),
    ) {
        LaunchedEffect(controls) {
            if (controls) { overlay = true; delay(250); runCatching { playButton.requestFocus() } }
        }
        VideoSurface(userData.pictureSize, player)

        if (loading && error == null) Spinner(Modifier.align(Alignment.Center), size = 96)

        error?.let { reason ->
            val retry = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { retry.requestFocus() } }
            ErrorCard(stringResource(CoreR.string.rec_play_failed), reason, Modifier.align(Alignment.Center)) {
                ActionButton(stringResource(CoreR.string.retry), { attempt++; start(position) }, icon = Icons.Outlined.Refresh, modifier = Modifier.focusRequester(retry))
                CancelButton(stringResource(CoreR.string.close), onClose, icon = Icons.Filled.Close)
            }
        }

        AnimatedVisibility(overlay && error == null, enter = fadeIn(motion()), exit = fadeOut(motion()), modifier = Modifier.align(Alignment.BottomCenter)) {
            RecordingBar(rec, position, duration, playing && !ended, ended, controls) {
                RecordingControls(
                    playing = playing && !ended,
                    playButton = playButton,
                    onBack = { seekBy(-SEEK_MS) },
                    onPlayPause = ::togglePause,
                    onForward = { seekBy(SEEK_MS) },
                    onRestart = { if (ended) togglePause() else { player.seekTo(0); position = 0; poke() } },
                    onPictureSize = {
                        container.user.setPictureSize(userData.pictureSize.next())
                    },
                    onClose = onClose,
                )
            }
        }
    }
}

private const val CONTROLS_MS = 8_000L

/** Keys the player handles even while its buttons are open. */
private val MEDIA = setOf(Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause, Key.MediaRewind, Key.MediaFastForward)

private val HANDLED = setOf(
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.Spacebar, Key.MediaPlay, Key.MediaPause,
    Key.DirectionLeft, Key.MediaRewind, Key.DirectionRight, Key.MediaFastForward, Key.DirectionUp, Key.DirectionDown,
)
