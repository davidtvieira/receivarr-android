package tv.receivarr.app.ui.player

import tv.receivarr.core.R as CoreR
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.key
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import tv.receivarr.app.core.util.MINUTE_MS
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.components.ConfirmDialog

/** The sleep timer's question waits this long for an answer before stopping. */
private const val ANSWER_S = 60

/**
 * Sleep timer (Settings): this long without a key press ([lastInput] unchanged), it asks; no
 * answer in a minute stops. [onKeep] (also Back) must count as input, which restarts it.
 */
@Composable
internal fun SleepTimer(lastInput: Int, channelId: String?, onKeep: () -> Unit, onStop: () -> Unit) {
    val minutes by appContainer.settings.sleepMinutes.collectAsState(0)
    var asking by remember { mutableStateOf(false) }
    var left by remember { mutableIntStateOf(ANSWER_S) }
    LaunchedEffect(lastInput, minutes, channelId) {
        asking = false
        if (minutes <= 0 || channelId == null) return@LaunchedEffect
        delay(minutes * MINUTE_MS)
        asking = true
        for (s in ANSWER_S downTo 1) {
            left = s
            delay(1_000)
        }
        asking = false
        onStop()
    }
    if (asking) {
        ConfirmDialog(
            title = stringResource(CoreR.string.sleep_title),
            message = stringResource(CoreR.string.sleep_message, left),
            confirm = stringResource(CoreR.string.sleep_stop),
            dismiss = stringResource(CoreR.string.sleep_keep),
            onConfirm = { asking = false; onStop() },
            onDismiss = { asking = false; onKeep() },
        )
    }
}
