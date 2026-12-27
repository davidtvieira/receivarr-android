package tv.receivarr.app.ui.player

import tv.receivarr.app.core.player.RecordingToPlay
import tv.receivarr.app.core.ui.dayLabel
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.core.R as CoreR
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import tv.receivarr.app.ui.components.ChannelLogo
import tv.receivarr.app.core.ui.RoundButton
import tv.receivarr.app.ui.components.Pill
import tv.receivarr.app.ui.components.ProgressBar
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/** The buttons under the bar: back, play / pause (focused first), forward, from the start, picture size, close. */
@Composable
internal fun RecordingControls(
    playing: Boolean,
    playButton: FocusRequester,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onForward: () -> Unit,
    onRestart: () -> Unit,
    onPictureSize: () -> Unit,
    onClose: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(top = 8.px), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
        RoundButton(Icons.Filled.Replay10, null, onBack, contentDescription = "−10 s")
        RoundButton(
            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, onPlayPause,
            Modifier.focusRequester(playButton), size = 76.px,
            contentDescription = stringResource(if (playing) CoreR.string.pause else CoreR.string.play),
        )
        RoundButton(Icons.Filled.Forward10, null, onForward, contentDescription = "+10 s")
        Box(Modifier.weight(1f))
        RoundButton(Icons.Filled.SkipPrevious, stringResource(CoreR.string.rec_player_restart), onRestart)
        RoundButton(Icons.Outlined.AspectRatio, null, onPictureSize, contentDescription = stringResource(CoreR.string.fit))
        RoundButton(Icons.Filled.Close, stringResource(CoreR.string.close), onClose)
    }
}

/** Bottom bar: Recording pill, channel and title, when it was recorded, then the progress with elapsed / total. */
@Composable
internal fun RecordingBar(rec: RecordingToPlay, position: Long, duration: Long, playing: Boolean, ended: Boolean, controls: Boolean, buttons: @Composable () -> Unit) {
    val c = Theme.colors
    val locale = LocalConfiguration.current.locales[0]
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, c.bg.copy(alpha = 0.92f))))
            .padding(horizontal = Safe.horizontal).padding(top = 120.px, bottom = 56.px),
        verticalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
            Pill(stringResource(CoreR.string.rec_pill), c.tint, c.text)
            rec.channel?.let {
                ChannelLogo(it, Modifier.size(72.px, 40.px), nameFallback = true)
            }
            Text("${dayLabel(rec.from, locale)} · ${timeRange(rec.from, rec.to)}", style = Theme.type.body, color = c.muted, maxLines = 1)
        }
        Text(rec.title, style = Theme.type.h1, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.px)) {
            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = c.text, modifier = Modifier.size(40.px))
            Text(clock(position), style = Theme.type.body, color = c.text)
            val f = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            ProgressBar(f, Modifier.weight(1f), height = 8, track = c.text.copy(alpha = 0.2f))
            Text(if (duration > 0) clock(duration) else "--:--", style = Theme.type.body, color = c.textDim)
        }
        AnimatedVisibility(controls, enter = fadeIn(motion()), exit = fadeOut(motion())) { buttons() }
        AnimatedVisibility(!controls, enter = fadeIn(motion()), exit = fadeOut(motion())) {
            Text(
                stringResource(if (ended) CoreR.string.rec_player_ended else CoreR.string.rec_player_hint),
                style = Theme.type.body, color = c.muted,
            )
        }
    }
}

/** 1:05:09, or 05:09 under an hour. */
private fun clock(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}
