package tv.receivarr.mobile.ui

import tv.receivarr.app.core.data.DEFAULT_STEP_S
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.StepGlyph
import androidx.compose.material.icons.Icons
import tv.receivarr.app.core.player.stepInside
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.filled.Replay
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.core.player.PlaybackManager
import tv.receivarr.mobile.BuildConfig
import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.player.MvLayout
import tv.receivarr.app.core.player.PanelCategory
import tv.receivarr.app.core.player.PlayStatus
import tv.receivarr.app.core.player.rememberPosition
import tv.receivarr.app.core.player.rememberStreamInfo
import tv.receivarr.app.core.ui.resolve
import tv.receivarr.core.R as CoreR

private const val CONTROLS_MS = 8_000L

/**
 * The live and catch-up player, full screen and sideways. Tap: the banner and controls. Hold the
 * left side and drag: brightness; the right: volume. Pinch: fill or fit. The TV's channel list,
 * schedule, tracks, sleep timer and Multiview are all a button away.
 */
@Composable
fun PlayerScreen(container: CoreContainer, onClose: () -> Unit) {
    val playback = container.playback
    val multiview = container.multiview
    val state by playback.state.collectAsStateWithLifecycle()
    val recovering by playback.recovering.collectAsStateWithLifecycle()
    val user by container.user.data.collectAsStateWithLifecycle()
    val data by container.tv.data.collectAsStateWithLifecycle()
    val mv by multiview.state.collectAsStateWithLifecycle()
    val inPip by container.inPip.collectAsStateWithLifecycle()
    val now = rememberNow()
    /** Off on entering: only the loading shows, until a tap. */
    var controls by remember { mutableStateOf(false) }
    var input by remember { mutableIntStateOf(0) }
    /** The channel list; with [programmesOf], that channel's schedule instead. */
    var list by remember { mutableStateOf(false) }
    var programmesOf by remember { mutableStateOf<Channel?>(null) }
    var category by remember { mutableStateOf<PanelCategory?>(null) }
    /** Multiview: the empty screen the list was opened to fill, and a picked channel still to be placed. */
    var filling by remember { mutableStateOf<Int?>(null) }
    var picked by remember { mutableStateOf<Pair<Channel, List<Channel>>?>(null) }
    var details by remember { mutableStateOf<Airing?>(null) }
    var tracksOpen by remember { mutableStateOf(false) }
    val channel = state.channel
    val live = state.replayFrom == null
    val at = rememberPosition(playback, state, now)
    val programme = channel?.let { data.onNow(it, at) }
    val info = rememberStreamInfo(container, channel?.id, live)

    fun close() {
        playback.stop()
        onClose()
    }
    fun touch() { input++ }
    fun closeList() { list = false; programmesOf = null; filling = null }
    /** The list left with nothing picked: a multiview that has only empty screens to show is dropped. */
    fun dismissList() {
        if (filling != null && multiview.state.value.extras.all { it == null }) multiview.setLayout(MvLayout.SINGLE)
        closeList()
    }
    fun put(screen: Int, ch: Channel, order: List<Channel>) {
        if (screen > 0) multiview.place(screen, ch) else {
            playback.play(ch, order)
            // The screen being heard stays the one heard.
            multiview.setActive(multiview.state.value.active)
        }
    }
    /** A channel chosen: straight in with one screen or while one is empty, else it asks which to replace. */
    fun tune(ch: Channel, order: List<Channel>) {
        // The empty screen tapped, or else the first one there is.
        val empty = filling ?: multiview.state.value.extras.indexOfFirst { it == null }.takeIf { it >= 0 }?.plus(1)
        when {
            multiview.state.value.layout == MvLayout.SINGLE -> playback.play(ch, order)
            empty != null -> put(empty, ch, order)
            else -> picked = ch to order
        }
    }
    // Back steps out: list → controls → leave.
    BackHandler {
        when {
            list -> if (programmesOf != null) programmesOf = null else dismissList()
            controls && state.channel != null -> controls = false
            else -> close()
        }
    }
    // Muting lasts as long as the player is open.
    DisposableEffect(Unit) { onDispose { multiview.close(); multiview.setMuted(false) } }
    LocalActivity.current?.let { Immersive(it) }
    LaunchedEffect(channel?.id) { controls = false }
    LaunchedEffect(inPip) { if (inPip) { controls = false; closeList(); details = null } }
    LaunchedEffect(controls, input, state.paused, list) {
        if (controls && !state.paused && !list) {
            delay(CONTROLS_MS)
            controls = false
        }
    }
    val levels = rememberLevels()
    val step by container.settings.rewindStepSec.collectAsStateWithLifecycle(DEFAULT_STEP_S)
    /** The double tap just made, shown on its side for a moment. */
    var skipped by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    LaunchedEffect(skipped) { if (skipped != null) { delay(600); skipped = null } }
    val haptics = LocalHapticFeedback.current
    val pinch = remember { PicturePinch() }
    SleepTimer(container, input, channel?.id, onKeep = ::touch, onStop = ::close)

    Box(
        Modifier.fillMaxSize().background(Ink)
            .playerTaps(
                onTap = { controls = !controls; input++ },
                onSkip = { forward ->
                    // Only the one video, and only where there is something to go back in.
                    if (multiview.state.value.layout == MvLayout.SINGLE && playback.canRewind) {
                        playback.skip((if (forward) step else -step) * 1_000L)
                        skipped = forward to ++input
                    }
                },
            )
            .playerGestures(
                levels,
                onHold = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                onPinch = { pinch.move(container.user.data.value.pictureSize, it) },
                onPinched = { container.user.setPictureSize(pinch.end(container.user.data.value.pictureSize, it)) },
            ),
    ) {
        Screens(
            container, mv, state, user.pictureSize, controls && !inPip && !list, pinch,
            onTap = { controls = !controls; touch() },
            onChange = {
                // An empty screen is filled directly; a screen with a channel asks, after the list. The sound stays put.
                filling = it.takeIf { i -> i > 0 && multiview.state.value.extras.getOrNull(i - 1) == null }
                list = true
            },
        )
        if (mv.layout == MvLayout.SINGLE && recovering && state.status !is PlayStatus.Failed) Recovering(inPip, Modifier.align(Alignment.Center))
        else if (mv.layout == MvLayout.SINGLE) when (val status = state.status) {
            is PlayStatus.Connecting, is PlayStatus.Reconnecting -> Loader(Modifier.align(Alignment.Center))
            is PlayStatus.Failed -> Column(
                Modifier.align(Alignment.Center).widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(status.message.resolve(), color = Paper)
                status.reason?.let { Text(it, color = Paper.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall) }
                if (!status.final) ActionButton(stringResource(CoreR.string.retry), playback::retryNow, Icons.Outlined.Refresh)
            }
            else -> {}
        }
        LevelBadge(levels, Modifier.align(Alignment.TopCenter).padding(top = 24.dp))
        // With the controls up, their own buttons are already there.
        skipped?.takeIf { !controls }?.let { (forward, _) ->
            Box(
                Modifier.align(if (forward) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 56.dp)
                    .background(Ink.copy(alpha = 0.65f), CircleShape).padding(12.dp),
            ) { StepGlyph(Icons.Filled.Replay, (if (forward) "+" else "−") + "$step s", 40.dp, Paper, stepInside(step), mirrored = forward) }
        }
        if (controls && !inPip && channel != null) {
            PlayerControls(
                container, channel, programme, at, live, info, user.pictureSize,
                onClose = ::close, onTouch = ::touch,
                onList = { list = true; controls = false },
                onDetails = { programme?.let { details = Airing(channel, it) } },
                onTracks = { tracksOpen = true },
                onLayout = { l ->
                    val heard = multiview.state.value.active
                    multiview.setLayout(l)
                    // Several screens have no play button: none is left paused.
                    if (multiview.state.value.layout != MvLayout.SINGLE && state.paused) playback.togglePause()
                    // A new empty screen is active: open the list to fill it.
                    // The new screen is filled from the list; the sound stays where it was, not with the new channel.
                    val after = multiview.state.value
                    val empty = after.active
                    multiview.setActive(if (heard <= after.extras.size) heard else 0)
                    if (empty > 0) { filling = empty; list = true; controls = false }
                },
            )
        }
        // A tap beside the channel list closes it.
        if (list) Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { dismissList() })
        AnimatedVisibility(list, Modifier.align(Alignment.CenterStart), enter = slideInHorizontally(motion()) { -it } + fadeIn(motion()), exit = slideOutHorizontally(motion()) { -it } + fadeOut(motion())) {
            ChannelPanel(
                container, current = channel?.id, start = category, programmesOf = programmesOf,
                onProgrammesOf = { programmesOf = it }, onClose = ::dismissList,
                onDetails = { details = it },
                onTune = { ch, order, from ->
                    category = from
                    tune(ch, order)
                    closeList()
                },
            )
        }
        if (tracksOpen) TracksSheet(container) { tracksOpen = false }
        details?.let { a -> ProgrammeSheet(container, a, onPlay = { ch, order -> tune(ch, order) }) { details = null } }
        picked?.let { (ch, order) -> PlaceDialog(container, ch, onPick = { picked = null; put(it, ch, order) }) { picked = null } }
        if (BuildConfig.DEBUG && !inPip && state.status != PlayStatus.Playing) {
            PlayerState(playback, state.status, now, Modifier.align(Alignment.Center).padding(top = 150.dp))
        }
    }
}

/** Debug builds only: where a stream is stuck (the app's state, the player's, and what has arrived). */
@Composable
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun PlayerState(playback: PlaybackManager, status: PlayStatus, now: Long, modifier: Modifier) {
    var seconds by remember(status) { mutableIntStateOf(0) }
    LaunchedEffect(status) {
        while (true) {
            delay(1_000)
            seconds++
        }
    }
    val p = playback.player
    val phase = listOf("?", "idle", "buffering", "ready", "ended").getOrElse(p.playbackState) { "?" }
    Text(
        "${status.javaClass.simpleName} ${seconds}s · player $phase · buffered ${p.totalBufferedDuration / 1000}s · " +
            "read ${p.bufferedPosition / 1000}s · ${p.videoFormat?.let { "${it.sampleMimeType} ${it.width}x${it.height}" } ?: "no video yet"}" +
            (p.playerError?.let { " · ${it.errorCodeName}" } ?: "") +
            (if (playback.factory.softwareVideo) " · software decoder" else "") +
            // Every track of the stream: its format, whether this phone can play it and whether it is on.
            p.currentTracks.groups.joinToString("") { g ->
                "\n${g.mediaTrackGroup.getFormat(0).sampleMimeType} ${if (g.isSupported) "ok" else "unsupported"}${if (g.isSelected) " on" else ""}"
            },
        modifier.background(Ink.copy(alpha = 0.85f), MaterialTheme.shapes.small).padding(8.dp), color = Paper, style = MaterialTheme.typography.labelSmall,
    )
}

/** Sideways with the system bars away, while a player is up. */
@Composable
internal fun Immersive(activity: Activity) {
    DisposableEffect(activity) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        val before = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        barsAway = true
        onDispose {
            barsAway = false
            activity.requestedOrientation = before
            bars.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/** Back in the app and no picture yet: nothing for a blink, then the loader, and what it is about if it takes longer. */
@Composable
private fun Recovering(small: Boolean, modifier: Modifier) {
    var waited by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { delay(300); waited = 1; delay(1_700); waited = 2 }
    if (waited == 0) return
    Box(modifier, contentAlignment = Alignment.Center) {
        Loader()
        // Under the loader, which stays in the middle.
        AnimatedVisibility(waited == 2 && !small, Modifier.offset(y = 56.dp), enter = fadeIn(motion()), exit = fadeOut(motion())) {
            Text(stringResource(CoreR.string.player_recovering), color = Paper, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
