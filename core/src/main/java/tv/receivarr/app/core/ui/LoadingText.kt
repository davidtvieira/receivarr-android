package tv.receivarr.app.core.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import tv.receivarr.app.core.tailnet.Tailnet
import tv.receivarr.app.core.tailnet.TailnetState
import tv.receivarr.core.R

/** What the app is busy with while it opens. */
enum class LoadingStep(@StringRes val text: Int) {
    TAILSCALE(R.string.loading_tailscale),
    SIGN_IN(R.string.loading_sign_in),
    CHANNELS(R.string.loading_channels),
    GUIDE(R.string.loading_guide),
    LOGOS(R.string.loading_logos),
}

/** Each one can be read: a step that is over sooner is only passed by. Nothing waits for it. */
private const val READ_MS = 700L

/** Nothing can be asked before Tailscale is up: then that is what is being waited for. */
internal fun LoadingStep?.with(tailscale: TailnetState): LoadingStep? =
    if (this == LoadingStep.SIGN_IN && tailscale.on && tailscale.state in setOf("Starting", "NoState")) LoadingStep.TAILSCALE else this

/**
 * Under the spinner of the opening screen, the one place that says what is being loaded: one step
 * fades into the next. Always one line tall, so nothing moves when the first comes.
 */
@Composable
fun LoadingText(steps: StateFlow<LoadingStep?>, style: TextStyle, modifier: Modifier = Modifier) {
    val step by steps.collectAsState()
    val tailscale by Tailnet.state.collectAsState()
    var shown by remember { mutableStateOf<LoadingStep?>(null) }
    LaunchedEffect(Unit) { snapshotFlow { step.with(tailscale) }.collect { shown = it; if (it != null) delay(READ_MS) } }
    Box(modifier, contentAlignment = Alignment.Center) {
        BasicText(" ", style = style)
        AnimatedContent(
            shown,
            transitionSpec = {
                (fadeIn(motion()) + slideInVertically(motion()) { it / 2 }) togetherWith (fadeOut(motion()) + slideOutVertically(motion()) { -it / 2 })
            },
            contentAlignment = Alignment.Center, label = "loading",
        ) { s -> if (s != null) BasicText(stringResource(s.text), style = style, maxLines = 1) }
    }
}
