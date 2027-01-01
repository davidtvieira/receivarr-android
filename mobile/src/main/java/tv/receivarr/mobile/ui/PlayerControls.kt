package tv.receivarr.mobile.ui

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
import tv.receivarr.mobile.pipParams
import tv.receivarr.app.core.ui.LocalButtonMetrics
import androidx.compose.runtime.CompositionLocalProvider
import tv.receivarr.app.core.player.PlayStatus
import androidx.compose.foundation.layout.Spacer
import tv.receivarr.app.core.data.DEFAULT_STEP_S
import tv.receivarr.app.core.player.stepLabel
import tv.receivarr.app.core.ui.SecondaryButton
import tv.receivarr.app.core.ui.LocalColors
import tv.receivarr.app.core.ui.RoundButton
import androidx.compose.ui.graphics.vector.ImageVector
import tv.receivarr.app.core.player.icon
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.outlined.History
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.data.PictureSize
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.model.StreamInfo
import tv.receivarr.app.core.player.LiveBadge
import tv.receivarr.app.core.player.LocalRewind
import tv.receivarr.app.core.player.MvLayout
import tv.receivarr.app.core.player.behindLabel
import tv.receivarr.app.core.player.label
import tv.receivarr.app.core.player.liveBadge
import tv.receivarr.app.core.player.next
import tv.receivarr.app.core.player.stepInside
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.app.core.ui.minutesLabel
import tv.receivarr.app.core.ui.rewindTrack
import tv.receivarr.app.core.player.barSpan
import tv.receivarr.app.core.ui.streamPills
import tv.receivarr.core.R as CoreR

private const val HOUR = 60 * 60_000L

/** Over the video: the banner on top, play in the middle, the bar and the buttons at the bottom. */
@Composable
internal fun BoxScope.PlayerControls(
    container: CoreContainer, channel: Channel, programme: Programme?, position: Long, live: Boolean, info: StreamInfo?, size: PictureSize,
    onClose: () -> Unit, onTouch: () -> Unit, onList: () -> Unit, onDetails: () -> Unit,
    onTracks: () -> Unit, onLayout: (MvLayout) -> Unit,
) {
    val playback = container.playback
    val user by container.user.data.collectAsStateWithLifecycle()
    val favourite = channel.id in user.profile.favs
    val state by playback.state.collectAsStateWithLifecycle()
    val config by container.session.config.collectAsStateWithLifecycle()
    val tracks by playback.tracks.collectAsStateWithLifecycle()
    val step by container.settings.rewindStepSec.collectAsStateWithLifecycle(DEFAULT_STEP_S)
    // As on the TV: live, the server's rewind limit; replaying, the channel's whole catch-up.
    val liveRewind = if (config.catchup) minOf(channel.archiveDays * 24L, config.rewindHours.toLong()).coerceAtLeast(0) * HOUR else 0L
    val rewind = if (config.catchup && channel.archiveDays > 0 && state.replayFrom != null) channel.archiveDays * 24 * HOUR else liveRewind
    // Local rewind makes any live channel one that can be gone back in.
    val local by playback.local.collectAsStateWithLifecycle()
    val lag by playback.behind.collectAsStateWithLifecycle()
    val keeps by playback.keeps.collectAsStateWithLifecycle()
    val canRewind = rewind > 0 || keeps
    val badge = liveBadge(!live, state.rewound, lag)
    val scrim = Ink.copy(alpha = 0.65f)

    // Several screens are several channels: nothing here is about one of them.
    val mv by container.multiview.state.collectAsStateWithLifecycle()
    if (mv.layout != MvLayout.SINGLE) {
        BackButton(onClose, Modifier.align(Alignment.TopStart).safeDrawingPadding().padding(8.dp), tint = Paper, background = scrim)
        Row(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(8.dp).background(scrim, CircleShape).padding(horizontal = 8.dp)) {
            RoundButton(Icons.AutoMirrored.Outlined.List, stringResource(CoreR.string.player_categories), { onTouch(); onList() }, tint = Paper)
            LayoutButton(container, onTouch, onLayout)
            SizeButton(container, size, onTouch)
            MiniButton(container, onTouch)
        }
        return
    }

    Row(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().background(scrim).safeDrawingPadding().padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BackButton(onClose, tint = Paper)
        Text("${channel.num}", color = Paper.copy(alpha = 0.7f))
        Logo(channel, Modifier.size(56.dp, 32.dp), overVideo = true)
        if (channel.archiveDays > 0) Icon(Icons.Outlined.History, pluralStringResource(CoreR.plurals.player_catchup_days, channel.archiveDays, channel.archiveDays), Modifier.size(18.dp), tint = Paper.copy(alpha = 0.7f))
        when (badge) {
            // Live already: a tap jumps to the newest picture downloaded.
            LiveBadge.LIVE -> Box(Modifier.clip(CircleShape).clickable { onTouch(); playback.skipToNewest() }) {
                Pill(stringResource(CoreR.string.pill_live), Theme.colors.danger, Paper)
            }
            LiveBadge.REWOUND -> Pill(stringResource(CoreR.string.pill_rewound), Theme.colors.accent, Theme.colors.onAccent)
            LiveBadge.REPLAY -> Pill(stringResource(CoreR.string.pill_replay), Theme.colors.accent, Theme.colors.onAccent)
        }
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            streamPills(info).forEach { Pill(it, scrim, Paper) }
        }
    }

    Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        fun zap(by: Int) { playback.zap(by); onTouch() }
        RoundButton(Icons.Filled.SkipPrevious, stringResource(CoreR.string.player_previous_channel), { zap(-1) }, tint = Paper, background = scrim)
        // While it loads the spinner is here, with nothing over it.
        val recovering by playback.recovering.collectAsStateWithLifecycle()
        if (recovering || state.status is PlayStatus.Connecting || state.status is PlayStatus.Reconnecting) Spacer(Modifier.size(72.dp))
        else {
            if (canRewind) RoundButton(
                Icons.Filled.Replay, "−${stepLabel(step)}", { playback.skip(-step * 1_000L); onTouch() },
                size = 56.dp, tint = Paper, background = scrim, inside = stepInside(step), iconSize = 40.dp,
            )
            RoundButton(
                if (state.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, stringResource(if (state.paused) CoreR.string.play else CoreR.string.pause),
                { playback.togglePause(); onTouch() }, size = 72.dp, tint = Paper, background = scrim, iconSize = 40.dp,
            )
            if (canRewind) RoundButton(
                Icons.Filled.Replay, "+${stepLabel(step)}", { playback.skip(step * 1_000L); onTouch() },
                size = 56.dp, tint = Paper, background = scrim, enabled = badge != LiveBadge.LIVE, inside = stepInside(step), mirrored = true, iconSize = 40.dp,
            )
        }
        RoundButton(Icons.Filled.SkipNext, stringResource(CoreR.string.player_next_channel), { zap(1) }, tint = Paper, background = scrim)
    }

    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(scrim).safeDrawingPadding().padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (programme != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(programme.title, Modifier.weight(1f, fill = false), color = Paper, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (position in programme.start until programme.end) {
                    Pill(stringResource(CoreR.string.time_left, minutesLabel(programme.minutesLeft(position))), Theme.colors.accent, Theme.colors.onAccent)
                }
            }
        }
        val held = local
        val past = !live && !state.rewound
        if (held != null || rewind > 0) {
            SeekRow(programme, rewind, liveRewind, held, lag, position, live, past, onTouch, playback::seekBar)
        } else if (programme != null) {
            ProgressRow(programme, if (live) lag else System.currentTimeMillis() - position, past)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Behind live, the way back; at live the badge at the top says so, and nothing here does.
            // Slim, so it doesn't weigh on the picture; a finger still has the usual room around it.
            val slim = LocalButtonMetrics.current.copy(height = 28.dp, sidePadding = 12.dp, topPadding = 4.dp, gap = 6.dp, icon = 12.dp)
            if (badge != LiveBadge.LIVE) CompositionLocalProvider(LocalButtonMetrics provides slim, LocalColors provides LocalColors.current.copy(text = Paper)) {
                SecondaryButton(stringResource(CoreR.string.go_live), { onTouch(); playback.skipToNewest() }, null)
            }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.End) {
            @Composable
            fun Action(icon: ImageVector, label: String, onClick: () -> Unit) = RoundButton(icon, label, { onTouch(); onClick() }, tint = Paper)
            MuteButton(container, onTouch)
            Action(Icons.AutoMirrored.Outlined.List, stringResource(CoreR.string.player_categories), onClick = onList)
            // The channel being watched, in or out of the favourites.
            Action(
                if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                stringResource(if (favourite) CoreR.string.fav_remove else CoreR.string.fav_add),
            ) { container.toggleFavourite(channel.id) }
            if (programme != null) Action(Icons.Outlined.Info, stringResource(CoreR.string.more_info), onClick = onDetails)
            if (tracks.any) Action(Icons.Outlined.Subtitles, stringResource(CoreR.string.tracks), onClick = onTracks)
            LayoutButton(container, onTouch, onLayout)
            SizeButton(container, size, onTouch)
            MiniButton(container, onTouch)
            }
        }
    }
}

/** Silences this app alone: the phone's volume and other apps stay as they are. */
@Composable
private fun MuteButton(container: CoreContainer, onTouch: () -> Unit) {
    val muted by container.playback.muted.collectAsStateWithLifecycle()
    RoundButton(
        if (muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
        stringResource(if (muted) CoreR.string.player_unmute else CoreR.string.player_mute),
        { onTouch(); container.multiview.setMuted(!muted) }, tint = if (muted) Theme.colors.accent else Paper,
    )
}

/** Multiview's layouts, when the account has the streams for more than one. */
@Composable
private fun LayoutButton(container: CoreContainer, onTouch: () -> Unit, onLayout: (MvLayout) -> Unit) {
    val account by container.session.account.collectAsStateWithLifecycle()
    val layouts = remember(account) { container.multiview.layouts }
    if (layouts.size <= 1) return
    Box {
        var menu by remember { mutableStateOf(false) }
        val mv by container.multiview.state.collectAsStateWithLifecycle()
        RoundButton(Icons.Outlined.GridView, stringResource(CoreR.string.mv_title), { onTouch(); menu = true }, tint = Paper)
        DropdownMenu(menu, { menu = false }) {
            for (l in layouts) DropdownMenuItem(
                { Text(stringResource(l.label)) }, { menu = false; onLayout(l) },
                leadingIcon = { Icon(l.icon, null) },
                trailingIcon = if (l == mv.layout) { { Text("✓") } } else null,
            )
        }
    }
}

/** Fill or fit. */
@Composable
private fun SizeButton(container: CoreContainer, size: PictureSize, onTouch: () -> Unit) {
    val sizeName = size.next().label()
    RoundButton(Icons.Outlined.AspectRatio, stringResource(CoreR.string.fit), {
        onTouch()
        container.user.setPictureSize(size.next())
        container.toasts.info(CoreR.string.player_picture, sizeName)
    }, tint = Paper)
}

/** Android's small floating window, over other apps. */
@Composable
private fun MiniButton(container: CoreContainer, onTouch: () -> Unit) {
    val activity = LocalActivity.current
    if (!container.pipSupported) return
    RoundButton(Icons.Outlined.PictureInPictureAlt, stringResource(CoreR.string.player_mini), {
        onTouch()
        runCatching { activity?.run { enterPictureInPictureMode(container.pipParams(this)) } }
    }, tint = Paper)
}

/**
 * The bar that can be dragged: the programme, or up to live when there is none to go by ([barSpan]). Playback moves when the finger lifts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekRow(
    programme: Programme?, windowMs: Long, liveWindowMs: Long, local: LocalRewind?, lag: Long, position: Long, live: Boolean, past: Boolean,
    onTouch: () -> Unit, onSeek: (at: Long, now: Long) -> Unit,
) {
    val now = System.currentTimeMillis()
    val (start, end, min, archive) = barSpan(programme, windowMs, liveWindowMs, local?.wantMs ?: 0, local?.keptMs ?: 0, position, now)
    val span = (end - start).coerceAtLeast(1L)
    var draft by remember(programme?.start) { mutableStateOf<Long?>(null) }
    // Live, by this bar's own clock: [position] is updated less often, and would leave the dot short of the end.
    val at = (draft ?: if (live) now - lag else position).coerceIn(minOf(min, now), now)
    fun share(t: Long) = ((t - start).toFloat() / span).coerceIn(0f, 1f)
    val behind = draft?.let { now - it } ?: if (live) lag else now - position
    val accent = Theme.colors.accent
    Row(Modifier.heightIn(min = BAR_HEIGHT), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (archive) hhmm(start) else behindLabel(span), color = Paper, style = MaterialTheme.typography.labelMedium)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            // The slider draws no track of its own; inset by half the handle, so it ends where the handle stops.
            Canvas(Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(6.dp)) {
                rewindTrack(share(at), share(now), accent = accent, track = Paper.copy(alpha = 0.3f), height = size.height)
            }
            DotSlider(
                share(at),
                { draft = (start + (it.toDouble() * span).toLong()).coerceIn(minOf(min, now), now); onTouch() },
                onDone = {
                    draft?.let { onSeek(it, now) }
                    draft = null
                },
                colors = SliderDefaults.colors(activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
            )
        }
        BarEnd(
            when {
                // A past programme is not behind live: its end, or where the finger is.
                past && archive -> hhmm(draft ?: end)
                behind >= 1_000 -> behindLabel(behind)
                else -> if (archive) hhmm(end) else ""
            },
        )
    }
}

/** A slider's own height, for both bars: the panel stays as tall when going back becomes possible. */
private val BAR_HEIGHT = 48.dp

/** The same bar with nothing to go back in: how far the programme has got, and nothing to drag. */
@Composable
private fun ProgressRow(programme: Programme, behind: Long, past: Boolean) {
    val now = System.currentTimeMillis()
    val span = (programme.end - programme.start).coerceAtLeast(1L)
    fun share(t: Long) = ((t - programme.start).toFloat() / span).coerceIn(0f, 1f)
    val accent = Theme.colors.accent
    Row(Modifier.heightIn(min = BAR_HEIGHT), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(hhmm(programme.start), color = Paper, style = MaterialTheme.typography.labelMedium)
        Canvas(Modifier.weight(1f).padding(horizontal = 6.dp).height(6.dp)) {
            rewindTrack(share(now - behind), share(now), accent = accent, track = Paper.copy(alpha = 0.3f), height = size.height)
        }
        BarEnd(if (past || behind < 1_000) hhmm(programme.end) else behindLabel(behind))
    }
}

/** What the bar's right end says. As wide as it gets, so the bar doesn't change length under the finger. */
@Composable
private fun BarEnd(text: String) =
    Text(text, Modifier.widthIn(min = 72.dp), color = Paper, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End, maxLines = 1)

/** The phone's slider: a small dot for a handle, in place of Material's tall stick. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DotSlider(
    value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float> = 0f..1f,
    colors: SliderColors = SliderDefaults.colors(), onDone: (() -> Unit)? = null,
) {
    // The state is told each new value, as Material's own slider does: left alone it stays where it began.
    val state = remember(range) { SliderState(value, trackRange = range) }
    state.value = value
    Slider(
        state, onChange,
        onValueChangeFinished = onDone, colors = colors,
        // As tall as the track (16 dp), which the slider lines it up with by the top: the dot sits in the middle.
        thumb = {
            Box(Modifier.size(width = 12.dp, height = 16.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
        },
    )
}
