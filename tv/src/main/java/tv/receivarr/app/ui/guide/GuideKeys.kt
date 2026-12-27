package tv.receivarr.app.ui.guide

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/**
 * The remote on the grid: arrows move [cursor] by time, Space / Yellow goes to now, Info opens
 * the programme, OK opens it ([onPress] true: held), Red toggles the favourite.
 */
internal fun Modifier.guideKeys(
    nav: GuideNavigator,
    /** Read at each key: several can arrive before the screen is drawn again. */
    current: () -> GuideCursor,
    enabled: Boolean,
    longPress: LongPress,
    move: (GuideCursor) -> Unit,
    onPress: (long: Boolean) -> Unit,
    onInfo: () -> Unit,
    onFavourite: () -> Unit,
) = onPreviewKeyEvent { e ->
    if (!enabled) return@onPreviewKeyEvent false
    val cursor = current()
    val down = e.type == KeyEventType.KeyDown
    when (e.key) {
        Key.DirectionRight -> { if (down) move(nav.right(cursor)); true }
        Key.DirectionDown -> { if (down) move(nav.down(cursor)); true }
        Key.DirectionLeft -> if (!down) cursor.programmeStart != null else nav.left(cursor)?.also(move) != null
        Key.DirectionUp -> if (!down) cursor.row > 0 else nav.up(cursor)?.also(move) != null
        Key.Spacebar, Key.ProgramYellow -> { if (down) move(nav.now(cursor, System.currentTimeMillis())); true }
        Key.Info, Key.Menu -> {
            if (down) onInfo()
            true
        }
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
            // Long OK on a channel cell toggles the favourite; a short press opens it.
            if (down && e.nativeKeyEvent.repeatCount == 1 && !longPress.fired) {
                longPress.fired = true
                onPress(true)
            } else if (!down) {
                if (!longPress.fired) onPress(false)
                longPress.fired = false
            }
            true
        }
        Key.ProgramRed -> {
            if (down) onFavourite()
            true
        }
        else -> false
    }
}

/** Whether the OK being held has already done its long-press action. */
internal class LongPress {
    var fired = false
}
