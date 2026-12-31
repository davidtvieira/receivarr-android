package tv.receivarr.app.ui.player

import tv.receivarr.app.core.player.PlaybackState
import tv.receivarr.app.core.player.MvLayout
import tv.receivarr.app.core.player.label
import tv.receivarr.app.core.player.rememberStreamInfo
import tv.receivarr.app.core.player.rememberPosition
import tv.receivarr.app.core.player.next
import tv.receivarr.app.core.ui.rememberNow
import tv.receivarr.core.R as CoreR
import tv.receivarr.app.BuildConfig
import androidx.compose.runtime.rememberUpdatedState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.delay
import tv.receivarr.app.core.data.PictureSize
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.player.PlayStatus
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.components.Clock
import tv.receivarr.app.core.model.state
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

private const val OVERLAY_TIMEOUT_MS = 8_000L
private const val NUMBER_ENTRY_MS = 1_500L

/**
 * The player page: video alone, full screen. OK shows the banner (what's on), OK again the
 * full view (schedule cards, controls); both hide after 8 s without input. Up/Down change
 * channel (tuned 1 s after the last press), Left opens the channel list on the left (Left again:
 * its categories; Right on a channel: its programmes), Back steps out.
 */
@Composable
fun PlayerScreen(onClose: () -> Unit) {
    val container = appContainer
    val playback = container.playback
    val multiview = container.multiview
    val state by playback.state.collectAsState()
    val userData by container.user.data.collectAsState()
    val tvData by container.tv.data.collectAsState()
    val mv by multiview.state.collectAsState()
    val tracks by playback.tracks.collectAsState()
    val now by rememberNow(15_000)
    DisposableEffect(Unit) { onDispose { multiview.close() } }

    val ui = remember { PlayerUi() }
    val zapper = rememberZapper(ui)
    val close by rememberUpdatedState(onClose)
    val keys = remember { PlayerKeys(ui, zapper, playback, multiview) { close() } }
    val playButton = remember { FocusRequester() }
    val retryButton = remember { FocusRequester() }

    // Everything over the picture is about the screen being heard. Multiview's other screens are plain live channels.
    val extra = mv.active > 0
    val shown = if (extra) PlaybackState(mv.heard(state.channel), status = PlayStatus.Playing, order = state.order) else state
    val channel = shown.channel
    val live = shown.replayFrom == null
    val position = rememberPosition(playback, state, now)
    val at = if (extra) now else position
    val programme = channel?.let { tvData.onNow(it, at) }
    val info = rememberStreamInfo(appContainer, channel?.id, live)
    val autoFps by container.settings.autoFrameRate.collectAsState(false)
    val measured by playback.frameRate.collectAsState()
    AutoFrameRate(autoFps, measured)

    // Failed with Retry offered: Retry takes the focus, and OK presses it (not the banner).
    val retryShown = !extra && (state.status as? PlayStatus.Failed)?.final == false
    LaunchedEffect(retryShown, ui.overlay, ui.panel) {
        if (retryShown && !ui.overlay && !ui.panel) {
            delay(100)
            runCatching { retryButton.requestFocus() }
        }
    }

    LaunchedEffect(Unit) { ui.picture.requestFocus() }
    LaunchedEffect(ui.controls) {
        if (ui.controls) {
            delay(250) // once the controls have expanded
            runCatching { playButton.requestFocus() }
        }
    }
    // A screen closed from the controls takes its button along: the focus goes to the first one of the next.
    LaunchedEffect(mv.layout, mv.active) {
        if (ui.controls && ui.overlay) {
            delay(100)
            runCatching { playButton.requestFocus() }
        }
    }
    // Picture-in-picture: just the video in the small window, nothing over it.
    val inPip by container.inPip.collectAsState()
    LaunchedEffect(inPip) { if (inPip) ui.clear() }
    SleepTimer(ui.lastInput, channel?.id, onKeep = ui::touch, onStop = onClose)

    // Hide the overlay after 8 s without input (never while paused, in the panel or a menu).
    LaunchedEffect(ui.overlay, ui.lastInput, shown.paused, ui.panel, ui.tracks, ui.menuOpen, ui.details) {
        if (ui.overlay && !shown.paused && !ui.panel && !ui.tracks && !ui.menuOpen && ui.details == null) {
            delay(OVERLAY_TIMEOUT_MS)
            ui.overlay = false
            ui.controls = false
            ui.picture.requestFocus()
        }
    }
    // Typed channel number tunes after a pause.
    LaunchedEffect(ui.typed) {
        if (ui.typed.isEmpty()) return@LaunchedEffect
        delay(NUMBER_ENTRY_MS)
        tvData.channels.firstOrNull { it.num.toString() == ui.typed }?.let {
            val active = multiview.state.value.active
            if (active > 0) multiview.place(active, it) else playback.play(it)
        }
        ui.typed = ""
    }
    LaunchedEffect(ui.overlay) { if (ui.overlay && !ui.panel) runCatching { playButton.requestFocus() } }

    BackHandler { keys.onSystemBack() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Theme.colors.bg)
            .focusRequester(ui.picture)
            .focusProperties { onExit = { cancelFocusChange() } } // focus never leaves the player
            .onPreviewKeyEvent { e ->
                keys.onKey(e, retryShown, if (channel != null && programme != null) Airing(channel, programme) else null)
            }
            .focusable(),
    ) {
        MultiviewScreens(multiview, mv, state.channel, userData.pictureSize)

        val bannerShown = ui.overlay && !ui.panel
        // In the middle; with the banner up, a little higher, clear of it.
        val raised by animateDpAsState(if (bannerShown) (-80).px else 0.px, motion(), label = "status")
        StatusLayer(state.status, onRetry = playback::retryNow, retryButton, Modifier.align(Alignment.Center).offset { IntOffset(0, raised.roundToPx()) })

        AnimatedVisibility(bannerShown, Modifier.align(Alignment.TopEnd).padding(48.px), enter = fadeIn(motion()), exit = fadeOut(motion())) {
            Clock(backed = true)
        }

        AnimatedVisibility(bannerShown, enter = fadeIn(motion()), exit = fadeOut(motion())) {
            val sizeLabels = PictureSize.entries.associateWith { it.label() }
            PlayerOverlay(
                state = shown,
                extra = extra,
                programme = programme,
                now = now,
                position = at,
                playButton = playButton,
                onPictureSize = {
                    val next = userData.pictureSize.next()
                    container.user.setPictureSize(next)
                    container.toasts.info(CoreR.string.player_picture, sizeLabels.getValue(next))
                },
                onOpenTracks = if (tracks.any && !extra) ({ ui.tracks = true }) else null,
                layout = mv.layout,
                // Several screens: Left picks one of them, so the channel list has a button.
                onChannels = if (mv.layout != MvLayout.SINGLE) ({ ui.controls = false; ui.openPanel() }) else null,
                onMenu = { ui.menuOpen = it; ui.touch() },
                onLayout = { l ->
                    multiview.setLayout(l)
                    if (l == MvLayout.PIP) container.toasts.info(CoreR.string.mv_pip_hint)
                    // A new empty screen is active: open the list to fill it.
                    if (multiview.state.value.active > 0) { ui.controls = false; ui.openPanel() }
                },
                onAnyFocus = ui::touch,
                info = info,
                programmes = channel?.let { tvData.programmes(it) }.orEmpty(),
                controls = ui.controls,
                onOpenProgramme = { p -> channel?.let { ui.details = Airing(it, p) } },
            )
        }

        // While zapping: the usual bottom banner, for the channel being gone to (what's on there,
        // its bar), until it's tuned; then only the loading shows.
        zapper.target?.let { t ->
            PlayerOverlay(
                state = state.copy(channel = t, replayFrom = null, paused = false),
                programme = tvData.onNow(t, now),
                now = now,
                playButton = remember { FocusRequester() },
                onPictureSize = {},
                onOpenTracks = null,
                onAnyFocus = {},
            )
        }

        PlayerDetails(ui, state, shown)

        if (ui.tracks) {
            // A pick closes the panel.
            fun close() {
                ui.tracks = false
                ui.showOverlay()
            }
            TracksDialog(tracks, { playback.selectTrack(it); close() }, { playback.subtitlesOff(); close() }, onDismiss = ::close)
        }

        PlayerChannelList(ui, tvData, userData, channel?.id, now)
        TypedNumber(ui.typed)
        // Last, so it stays over everything.
        if (BuildConfig.DEBUG && !inPip) DebugStats(playback, autoFps, measured, Modifier.align(Alignment.TopCenter).padding(16.px))
    }
}
