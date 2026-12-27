package tv.receivarr.app.core.player

import tv.receivarr.app.core.CoreContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import tv.receivarr.app.core.model.StreamInfo
import tv.receivarr.app.core.player.PlaybackManager
import tv.receivarr.app.core.player.PlaybackState
import tv.receivarr.app.core.model.state

/**
 * Replaying: where the picture really is (read every second), so the programme, its bar and
 * the time left follow the playback, not the clock. Live: [now].
 */
@Composable
fun rememberPosition(playback: PlaybackManager, state: PlaybackState, now: Long): Long {
    val position by produceState(now, state.replayFrom, state.channel?.id) {
        if (state.replayFrom == null) return@produceState
        while (true) {
            value = playback.position()
            delay(1_000)
        }
    }
    val local by playback.local.collectAsState()
    return if (state.replayFrom == null) now - (local?.lagMs ?: 0) else position
}

/**
 * What the stream carries: Dispatcharr's own probe (checked every 15 s, so a switch to a
 * backup source shows), else what the player decoded.
 */
@Composable
fun rememberStreamInfo(container: CoreContainer, channelId: String?, live: Boolean): StreamInfo? {
    val decoded by container.playback.decoded.collectAsState()
    val probed by produceState<StreamInfo?>(null, channelId, live) {
        value = null
        if (channelId == null || !live) return@produceState
        while (true) {
            value = runCatching { container.session.streamInfo(channelId) }.getOrNull()
            delay(15_000)
        }
    }
    return probed ?: decoded
}
