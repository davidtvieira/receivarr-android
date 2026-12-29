package tv.receivarr.app.ui

import tv.receivarr.app.core.ui.resolved
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.type
import kotlinx.coroutines.delay
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.data.Stage
import androidx.compose.foundation.layout.size
import tv.receivarr.app.core.ui.LoadingBar
import tv.receivarr.app.core.ui.LoadingText
import tv.receivarr.app.ui.components.Spinner
import tv.receivarr.app.ui.components.ToastHost
import tv.receivarr.app.ui.components.appBackground
import tv.receivarr.app.ui.start.SetupScreen
import tv.receivarr.app.ui.start.SignInScreen
import tv.receivarr.app.core.ui.Motion
import tv.receivarr.app.ui.theme.ReceivarrTheme
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.AppMotion
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/** Top of the UI: picks the start-up stage, and hosts the toast over everything. */
@Composable
fun AppRoot() {
    val container = appContainer
    val stage by container.session.stage.collectAsState()
    val look by container.settings.look.collectAsState(Look())

    ReceivarrTheme(look.resolved()) {
        // Once loaded, the spinner fades out first, then the app fades in.
        var shown by remember { mutableStateOf<Stage>(Stage.Starting) }
        var loaderOut by remember { mutableStateOf(false) }
        val loaderAlpha by animateFloatAsState(if (loaderOut) 0f else 1f, motion(), label = "loader")
        val progress by container.session.progress.collectAsState()
        val bar by animateFloatAsState(progress, motion(), label = "progress")
        LaunchedEffect(stage) {
            // Loading again (another mode or server): the spinner is back, not still faded out.
            if (stage == Stage.Starting) loaderOut = false
            else if (shown == Stage.Starting) {
                loaderOut = true
                if (AppMotion.on) delay(Motion.DURATION.toLong())
            }
            shown = stage
        }
        Box(Modifier.fillMaxSize().appBackground().backInOnePress()) {
            AnimatedContent(shown, transitionSpec = { fadeIn(motion()) togetherWith fadeOut(motion()) }, label = "stage") { s ->
                Box(Modifier.fillMaxSize()) {
                    when (s) {
                        Stage.Starting -> Column(
                            Modifier.align(Alignment.Center).graphicsLayer { alpha = loaderAlpha },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(32.px),
                        ) {
                            Spinner(size = 112)
                            LoadingBar({ bar }, Theme.colors.accent, Theme.colors.text.copy(alpha = 0.15f), Modifier.size(360.px, 6.px))
                            LoadingText(container.session.step, Theme.type.body.copy(color = Theme.colors.muted))
                        }
                        Stage.Setup -> SetupScreen()
                        Stage.SignIn -> SignInScreen()
                        Stage.Ready -> MainScreen()
                    }
                }
            }
            // Under the clock, which stays readable.
            ToastHost(container.toasts, Modifier.align(Alignment.TopEnd).padding(top = 124.px, end = 48.px))
        }
    }
}

/**
 * Back that nothing on screen used goes straight to the app's own handling. Left to Compose, the first
 * press only moves the focus out of the group it is in, and Back seems to need two.
 */
@Composable
private fun Modifier.backInOnePress(): Modifier {
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher ?: return this
    // Only a press that began here counts: the release of one the player used does not.
    var pressed by remember { mutableStateOf(false) }
    return onKeyEvent { e ->
        if (e.key != Key.Back) return@onKeyEvent false
        if (e.type == KeyEventType.KeyDown) {
            pressed = true
            return@onKeyEvent true
        }
        if (pressed) back.onBackPressed()
        pressed.also { pressed = false }
    }
}
