package tv.receivarr.app.ui.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.player.Multiview
import tv.receivarr.app.core.player.MvLayout
import tv.receivarr.app.core.player.PlaybackManager
import tv.receivarr.app.ui.components.digit
import tv.receivarr.app.core.model.state

/** A system Back this soon after the player's own Back is the same press's release. */
private const val BACK_ECHO_MS = 1_000L

/** What the remote does on the player. */
internal class PlayerKeys(
    private val ui: PlayerUi,
    private val zapper: Zapper,
    private val playback: PlaybackManager,
    private val multiview: Multiview,
    private val onClose: () -> Unit,
) {
    private var backHandledAt = 0L

    /**
     * OK: picture → banner (the current programme) → full view (programme cards and controls).
     * There, OK goes to the focused button or card. Up/Down always zap. [retryShown]: the error
     * card offers Retry; [airing]: what's on the channel being watched.
     */
    fun onKey(e: KeyEvent, retryShown: Boolean, airing: Airing?): Boolean {
        val mv = multiview.state.value
        val split = mv.layout != MvLayout.SINGLE
        val ok = e.key == Key.DirectionCenter || e.key == Key.Enter
        if (ok && retryShown && !ui.overlay && !ui.panel) return false
        if (ok && !ui.controls && !ui.panel) {
            if (e.type == KeyEventType.KeyUp) {
                when {
                    // Multiview, picture only: an empty screen asks for its channel, one that plays shows its controls.
                    split && !ui.overlay ->
                        if (mv.heard(playback.state.value.channel) == null) ui.openPanel() else { ui.controls = true; ui.showOverlay() }
                    ui.overlay -> { ui.controls = true; ui.showOverlay() }
                    else -> ui.showOverlay()
                }
            }
            ui.touch()
            return true
        }
        // Back is handled on key down; its key up is swallowed too, or the system would
        // see a second Back (see onSystemBack) and step out twice.
        if (e.key == Key.Back && e.type == KeyEventType.KeyUp) return true
        if (e.type != KeyEventType.KeyDown) return false
        ui.touch()
        when (e.key) {
            Key.Back -> { backHandledAt = System.currentTimeMillis(); back() }
            Key.ChannelUp, Key.PageUp -> zapper.zap(1)
            Key.ChannelDown, Key.PageDown -> zapper.zap(-1)
            Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> { if (mv.active == 0) playback.togglePause(); ui.showOverlay() }
            else -> {
                val digit = e.key.digit()
                when {
                    digit != null -> ui.typed = (ui.typed + digit).takeLast(4)
                    ui.panel || ui.controls -> return false // let focus move between the controls
                    // Multiview, picture only: Left/Right pick the screen to hear and steer.
                    split && !ui.overlay && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight) ->
                        multiview.step(if (e.key == Key.DirectionLeft) -1 else 1)
                    // Left on the picture or the banner: the channel list, sliding in from the left.
                    e.key == Key.DirectionLeft -> ui.openPanel()
                    // Right on the picture or the banner: the details of what's on, from the right
                    // (skipping forward is the full view's button).
                    e.key == Key.DirectionRight -> if (airing != null) {
                        ui.overlay = false
                        ui.details = airing
                    }
                    // Picture-in-picture: Up swaps the two pictures, Down moves the small one.
                    mv.layout == MvLayout.PIP && !ui.overlay && e.key == Key.DirectionUp -> multiview.swap(mv.screenAt(1))
                    mv.layout == MvLayout.PIP && !ui.overlay && e.key == Key.DirectionDown -> multiview.moveCorner()
                    // Multiview: no zapping; channels change through the controls' list.
                    split && (e.key == Key.DirectionUp || e.key == Key.DirectionDown) -> Unit
                    // Up: next channel in the list, Down: previous (like CH+ / CH−), once the presses stop.
                    e.key == Key.DirectionUp -> zapper.zap(1)
                    e.key == Key.DirectionDown -> zapper.zap(-1)
                    else -> ui.showOverlay()
                }
            }
        }
        return true
    }

    /**
     * Back steps out: a channel change still waiting (cancelled: the current channel stays) or a
     * typed number → categories → channel list → full view → banner → picture → leave.
     */
    private fun back() {
        when {
            zapper.target != null -> zapper.cancel()
            ui.typed.isNotEmpty() -> ui.typed = ""
            ui.panelProgrammes != null -> ui.panelProgrammes = null
            ui.panelCategories -> ui.panelCategories = false
            ui.panel -> { ui.closePanel(); ui.picture.requestFocus() }
            ui.controls -> { ui.controls = false; ui.picture.requestFocus(); ui.touch() }
            ui.overlay -> ui.overlay = false
            else -> onClose()
        }
    }

    /**
     * Back normally arrives as a key (above); if focus has slipped off the player, the system
     * Back comes here instead of closing the app. The system also sees the release of a Back
     * just handled when that closed the focused part (the channel list): that one is ignored,
     * so one press steps out one level.
     */
    fun onSystemBack() {
        if (System.currentTimeMillis() - backHandledAt > BACK_ECHO_MS) back()
    }
}
