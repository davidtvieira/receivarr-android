package tv.receivarr.app.ui.components

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import kotlinx.coroutines.launch

/**
 * Marks a part of a screen as a section of its own, not cells of one grid: leaving it with
 * Up/Down goes to [up]/[down] (the start of the next section) instead of whatever lies
 * geometrically above or below. Null keeps the default move.
 */
@Composable
fun Modifier.section(up: FocusRequester? = null, down: FocusRequester? = null): Modifier {
    val scope = rememberCoroutineScope()
    return this
        .focusProperties {
            onExit = {
                val target = when (requestedFocusDirection) {
                    FocusDirection.Up -> up
                    FocusDirection.Down -> down
                    else -> null
                }
                if (target != null) {
                    cancelFocusChange()
                    scope.launch { runCatching { target.requestFocus() } }
                }
            }
        }
        .focusGroup()
}
