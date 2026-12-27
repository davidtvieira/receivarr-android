package tv.receivarr.app.ui.player

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.player.Multiview
import tv.receivarr.app.core.player.PlaybackManager
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.model.state

/** Quiet time after the last Up/Down before the channel is actually tuned. */
private const val ZAP_SETTLE_MS = 1_000L

/**
 * Up/Down move a target along the zap order at once (the banner shows it), but the channel is
 * only tuned once presses stop: scrolling past ten channels asks the server for one stream,
 * not ten. Steers the active screen: the main player, or one of Multiview's.
 */
@Stable
internal class Zapper(
    private val playback: PlaybackManager,
    private val multiview: Multiview,
    private val allChannels: () -> List<Channel>,
    private val ui: PlayerUi,
) {
    /** The channel being gone to; null when none is waiting. */
    var target by mutableStateOf<Channel?>(null)
        private set
    /** When the last press came (restarts the wait). */
    var pressedAt by mutableLongStateOf(0L)
        private set

    private fun order() = playback.state.value.order.ifEmpty { allChannels() }

    fun zap(delta: Int) {
        val order = order()
        if (order.isEmpty()) return
        val mv = multiview.state.value
        val from = target ?: (if (mv.active == 0) playback.state.value.channel else mv.extras.getOrNull(mv.active - 1))
        val i = order.indexOfFirst { it.id == from?.id }.coerceAtLeast(0)
        target = order[((i + delta) % order.size + order.size) % order.size]
        ui.overlay = false
        ui.controls = false
        pressedAt = System.currentTimeMillis()
    }

    /** Stays on the current channel. */
    fun cancel() {
        target = null
    }

    suspend fun tuneWhenSettled() {
        val channel = target ?: return
        delay(ZAP_SETTLE_MS)
        val active = multiview.state.value.active
        if (active == 0) playback.play(channel, order()) else multiview.place(active, channel)
        target = null
        // Tuned: the banner goes with [target], and only the loading shows (the overlay is off since the press).
    }
}

@Composable
internal fun rememberZapper(ui: PlayerUi): Zapper {
    val container = appContainer
    val zapper = remember(ui) { Zapper(container.playback, container.multiview, { container.tv.data.value.channels }, ui) }
    LaunchedEffect(zapper.target, zapper.pressedAt) { zapper.tuneWhenSettled() }
    return zapper
}
