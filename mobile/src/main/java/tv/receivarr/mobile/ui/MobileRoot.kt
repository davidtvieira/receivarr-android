package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.resolve
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import tv.receivarr.app.core.ui.resolved
import tv.receivarr.app.core.ui.motion
import tv.receivarr.core.R as CoreR
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.remember
import tv.receivarr.app.core.player.RecordingToPlay
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Airing
import kotlinx.coroutines.launch
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.CompositionLocalProvider
import tv.receivarr.app.core.data.Look
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.size
import tv.receivarr.app.core.ui.LoadingBar
import tv.receivarr.app.core.ui.LoadingText
import kotlinx.coroutines.delay
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.data.Stage
import tv.receivarr.app.core.data.Toasts

/** Picks the screen for where the app is, with messages and the update offer over it. */
@Composable
fun MobileRoot(container: CoreContainer) {
    val saved by container.settings.look.collectAsStateWithLifecycle(Look())
    MobileTheme(saved.resolved()) { Root(container) }
}

/** Replaying a past programme from anywhere (the details sheet): null outside the signed-in app. */
val LocalReplay = staticCompositionLocalOf<((Airing, Long) -> Unit)?> { null }

@Composable
private fun Root(container: CoreContainer) {
    val stage by container.session.stage.collectAsStateWithLifecycle()
    var watching by rememberSaveable { mutableStateOf(false) }
    var recording by remember { mutableStateOf<RecordingToPlay?>(null) }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            when (stage) {
                Stage.Starting -> Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Loader()
                    val progress by container.session.progress.collectAsStateWithLifecycle()
                    val bar by animateFloatAsState(progress, motion(), label = "progress")
                    LoadingBar({ bar }, Theme.colors.accent, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f), Modifier.size(200.dp, 4.dp))
                    LoadingText(container.session.step, MaterialTheme.typography.bodyMedium.copy(color = Theme.colors.muted))
                }
                Stage.Setup -> SetupScreen(container)
                Stage.SignIn -> SignInScreen(container)
                Stage.Ready -> {
                    val scope = rememberCoroutineScope()
                    fun openLive(start: () -> Unit) {
                        if (watching) return start()
                        scope.launch {
                            if (!container.playback.hasFreeSlot()) return@launch
                            start()
                            watching = true
                        }
                    }
                    val play: (Channel, List<Channel>) -> Unit = { channel, order -> openLive { container.playback.play(channel, order) } }
                    val rec = recording
                    // Kept while the player is up: closing it returns to the same page, where it was.
                    val kept = rememberSaveableStateHolder()
                    CompositionLocalProvider(LocalReplay provides { airing, offset -> openLive { container.playback.replay(airing.channel, airing.programme, offset) } }) {
                        when {
                            rec != null -> RecordingPlayer(container, rec, onClose = { recording = null })
                            watching -> PlayerScreen(container, onClose = { watching = false })
                            else -> kept.SaveableStateProvider("main") { MainScreen(container, onPlay = play, onPlayRecording = { recording = it }) }
                        }
                    }
                    Prompts(container, watching, onStopWatching = { watching = false })
                }
            }
            ToastHost(container.toasts, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp, 16.dp, 16.dp, if (stage == Stage.Ready) 96.dp else 16.dp))
        }
    }
}

@Composable
private fun ToastHost(toasts: Toasts, modifier: Modifier) {
    val toast by toasts.current.collectAsStateWithLifecycle()
    val t = toast ?: return
    LaunchedEffect(t.id) {
        delay(t.kind.durationMs)
        toasts.dismiss(t.id)
    }
    Snackbar(modifier) { Text(t.text.resolve()) }
}
