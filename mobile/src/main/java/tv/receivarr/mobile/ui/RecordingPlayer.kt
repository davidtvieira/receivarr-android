package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.RoundButton
import androidx.compose.material.icons.filled.SkipPrevious
import tv.receivarr.app.core.player.resizeMode
import tv.receivarr.app.core.player.next
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.player.RecordingToPlay
import tv.receivarr.app.core.ui.dayLabel
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.core.R as CoreR

/** A recorded file, full screen and sideways: seek bar, ten seconds back and forward, picture size. */
@OptIn(UnstableApi::class)
@Composable
fun RecordingPlayer(container: CoreContainer, rec: RecordingToPlay, onClose: () -> Unit) {
    val user by container.user.data.collectAsStateWithLifecycle()
    var chrome by remember { mutableStateOf(true) }
    var ended by remember(rec.url) { mutableStateOf(false) }
    var loading by remember(rec.url) { mutableStateOf(true) }
    val player = remember(rec.url) {
        container.playback.stop() // one video at a time
        container.playback.factory.newPlayer().apply {
            setMediaSource(container.playback.factory.mediaSource(rec.url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                ended = state == Player.STATE_ENDED
                loading = state == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                container.toasts.error(CoreR.string.rec_play_failed)
                onClose()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    // Leaving the app: pause, so it doesn't play on unseen.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.playWhenReady = false }
    BackHandler(onBack = onClose)
    LocalActivity.current?.let { Immersive(it) }
    Box(Modifier.fillMaxSize().background(Ink)) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    keepScreenOn = true
                    this.player = player
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    // The title comes and goes with the player's own controls.
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> chrome = v == android.view.View.VISIBLE })
                }
            },
            update = { it.resizeMode = user.pictureSize.resizeMode },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (loading) Loader(Modifier.align(Alignment.Center))
        if (ended) ActionButton(stringResource(CoreR.string.rec_player_restart), { player.seekTo(0); player.play() }, Icons.Filled.SkipPrevious, Modifier.align(Alignment.Center))
        if (chrome) Row(
            Modifier.fillMaxWidth().background(Ink.copy(alpha = 0.6f)).safeDrawingPadding().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BackButton(onClose, tint = Paper)
            Column(Modifier.weight(1f)) {
                Text(rec.title, color = Paper, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text(
                    listOfNotNull(rec.channel?.name, dayLabel(rec.from, LocalConfiguration.current.locales[0]), timeRange(rec.from, rec.to)).joinToString(" · "),
                    color = Paper, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                )
            }
            RoundButton(Icons.Outlined.AspectRatio, stringResource(CoreR.string.fit), { container.user.setPictureSize(user.pictureSize.next()) }, tint = Paper)
        }
    }
}
