package tv.receivarr.app.ui

import tv.receivarr.app.core.ui.resolved
import tv.receivarr.app.core.player.RecordingToPlay
import tv.receivarr.app.core.ui.appColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tv.receivarr.app.AppContainer
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.ui.LocalIconLabels
import tv.receivarr.app.ui.player.PlayerScreen
import tv.receivarr.app.ui.player.RecordingPlayerScreen
import tv.receivarr.app.core.ui.LocalColors

/**
 * Whether a full-screen player is up, and opening them: live and catch-up in [PlayerScreen],
 * recordings (a file with a start and an end, not a channel) in their own.
 */
@Stable
internal class Players(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    liveOpen: Boolean,
) {
    var liveOpen by mutableStateOf(liveOpen)
        private set
    var recording by mutableStateOf<RecordingToPlay?>(null)

    val anyOpen get() = liveOpen || recording != null

    /** The player opens only once there's a free stream; at the limit just the red toast shows. */
    private fun openLive(start: () -> Unit) {
        if (liveOpen) return start()
        scope.launch {
            if (!container.playback.hasFreeSlot()) return@launch
            start()
            liveOpen = true
        }
    }

    fun play(channel: Channel, order: List<Channel>) = openLive { container.playback.play(channel, order) }

    /** [channel] live, zapping through every channel. */
    fun play(channel: Channel) = play(channel, container.tv.data.value.channels)

    fun replay(airing: Airing, offsetMs: Long) = openLive { container.playback.replay(airing.channel, airing.programme, offsetMs) }

    /** The live player is gone (its stream already stopped or never started). */
    fun closeLive() {
        liveOpen = false
    }
}

@Composable
internal fun rememberPlayers(): Players {
    val container = appContainer
    val scope = rememberCoroutineScope()
    // The live player comes back when the activity is rebuilt.
    return rememberSaveable(saver = Saver<Players, Boolean>({ it.liveOpen }, { Players(container, scope, it) })) {
        Players(container, scope, liveOpen = false)
    }
}

/** The players, over everything else. [onClosed]: put the focus back where the viewer left it. */
@Composable
internal fun PlayerLayer(players: Players, onClosed: () -> Unit) {
    val container = appContainer
    if (players.liveOpen) {
        PlayerTheme {
            PlayerScreen(
                onClose = {
                    container.playback.stop()
                    players.closeLive()
                    onClosed()
                },
            )
        }
    }
    players.recording?.let { r ->
        PlayerTheme {
            RecordingPlayerScreen(r, onClose = {
                players.recording = null
                onClosed()
            })
        }
    }
}

/** The players follow the theme (light or dark), with no labels under their icon buttons. */
@Composable
private fun PlayerTheme(content: @Composable () -> Unit) {
    val look by appContainer.settings.look.collectAsState(Look())
    CompositionLocalProvider(LocalColors provides appColors(look.resolved()), LocalIconLabels provides false, content = content)
}
