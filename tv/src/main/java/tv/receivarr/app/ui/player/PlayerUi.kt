package tv.receivarr.app.ui.player

import tv.receivarr.app.core.player.PanelCategory
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.key
import tv.receivarr.app.core.model.Airing

/** What is open over the picture, and the focus of the picture itself. */
@Stable
internal class PlayerUi {
    /** Off on entering: only the loading shows, until OK. */
    var overlay by mutableStateOf(false)
    /** TV style: the info banner first; OK again opens the controls under it. */
    var controls by mutableStateOf(false)
    /** A menu of the controls (layout) is open. */
    var menuOpen by mutableStateOf(false)
    var panel by mutableStateOf(false)
    /** The channel list's categories column (Left inside the list). */
    var panelCategories by mutableStateOf(false)
    /** The channel whose programmes the list shows on the right (Right on a channel). */
    var panelProgrammes by mutableStateOf<String?>(null)
    /**
     * The category a channel was last picked from in the left panel: the panel opens on it again,
     * and Up / Down stay in it. It lasts until the player closes.
     */
    var panelCategory by mutableStateOf<PanelCategory?>(null)
    var tracks by mutableStateOf(false)
    /** A programme card opened from the full view or the channel list: its details panel. */
    var details by mutableStateOf<Airing?>(null)
    /** A channel number being typed. */
    var typed by mutableStateOf("")
    /** Counts key presses and other input: restarts the hide and sleep timers. */
    var lastInput by mutableIntStateOf(0)
        private set

    /** Where the focus sits when nothing over the picture has it. */
    val picture = FocusRequester()

    fun touch() {
        lastInput++
    }

    fun showOverlay() {
        overlay = true
        touch()
    }

    /** The channel list takes the left edge alone: the banner goes. */
    fun openPanel() {
        overlay = false
        panel = true
    }

    fun closePanel() {
        panel = false
        panelCategories = false
        panelProgrammes = null
    }

    /** Just the video (picture-in-picture). */
    fun clear() {
        overlay = false
        controls = false
        closePanel()
        details = null
    }
}
