package tv.receivarr.app.ui.player

import tv.receivarr.app.core.data.DEFAULT_STEP_S
import tv.receivarr.app.core.player.LiveBadge
import tv.receivarr.app.core.player.liveBadge
import tv.receivarr.app.core.ui.minutesLabel
import tv.receivarr.core.R as CoreR
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.model.StreamInfo
import tv.receivarr.app.core.player.MvLayout
import tv.receivarr.app.core.player.PlaybackState
import tv.receivarr.app.core.util.DAY_MS
import tv.receivarr.app.core.util.HOUR_MS
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.components.Pill
import tv.receivarr.app.ui.components.section
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/** Info at the top (live pill, channel, programme, progress) and the control bar at the bottom. */
@Composable
fun PlayerOverlay(
    state: PlaybackState,
    programme: Programme?,
    now: Long,
    playButton: FocusRequester,
    onPictureSize: () -> Unit,
    /** Null hides the audio / subtitles button (nothing to pick). */
    onOpenTracks: (() -> Unit)?,
    onAnyFocus: () -> Unit,
    /** The source's details for the pills under the programme; null shows none. */
    info: StreamInfo? = null,
    /** The channel's guide, for the programme cards (before, now, next, later). */
    programmes: List<Programme> = emptyList(),
    /** The controls are open (Down); otherwise only the info banner shows. */
    controls: Boolean = false,
    /** Multiview: the current layout and picking another. */
    layout: MvLayout = MvLayout.SINGLE,
    onLayout: (MvLayout) -> Unit = {},
    /** A menu opened or closed (the overlay stays up while one is open). */
    onMenu: (Boolean) -> Unit = {},
    /** OK on a programme card other than the current one: its details panel. */
    onOpenProgramme: (Programme) -> Unit = {},
    /** Where the picture is: the clock when live, the playback position when replaying. */
    position: Long = now,
    /** One of Multiview's other screens: a plain live picture, with nothing to pause or go back in. */
    extra: Boolean = false,
    /** Opens the channel list; null hides its button. */
    onChannels: (() -> Unit)? = null,
) {
    val c = Theme.colors
    val channel = state.channel ?: return
    val playback = appContainer.playback
    val config by appContainer.session.config.collectAsState()
    // How far back the bar can go: rewinding live, the server's rewind limit; replaying, the
    // channel's whole catch-up (a programme from the guide can be days old, past that limit).
    val catchUp = !extra && config.catchup && channel.archiveDays > 0
    val liveRewindMs = if (catchUp) minOf(channel.archiveDays * 24L, config.rewindHours.toLong()) * HOUR_MS else 0L
    val rewindMs = if (catchUp && state.replayFrom != null) channel.archiveDays * DAY_MS else liveRewindMs
    val stepSec by appContainer.settings.rewindStepSec.collectAsState(DEFAULT_STEP_S)
    val barFocus = remember { FocusRequester() }
    // Local rewind makes any live channel one that can be gone back in.
    val local = playback.local.collectAsState().value.takeUnless { extra }
    val lag = playback.behind.collectAsState().value.takeUnless { extra } ?: 0
    // A past programme, opened from the guide.
    val past = state.replayFrom != null && !state.rewound
    val keeps by playback.keeps.collectAsState()
    val canRewind = rewindMs > 0 || (keeps && !extra)
    val hasBar = local != null || rewindMs > 0
    // Scrubbing: where OK on the bar would go (shown in the badge), null when not scrubbing.
    var scrubAt by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(controls) { if (!controls) scrubAt = null }
    // The current programme's card: where Up from the bar or any button always goes.
    val railEntry = remember { FocusRequester() }

    // TV style: one flat, slightly see-through strip across the bottom, the picture left as it is above it.
    // The banner (channel, programme, bar) shows first; OK grows the cards in above it and the
    // buttons under it, without moving what's there.
    Column(
        Modifier
            .fillMaxSize()
            .wrapContentHeight(Alignment.Bottom)
            .background(c.bg.copy(alpha = 0.85f))
            .padding(top = 24.px, bottom = Safe.vertical)
            .onFocusChanged { if (it.hasFocus) onAnyFocus() },
        verticalArrangement = Arrangement.spacedBy(16.px),
    ) {
        // The side padding, on each row but the programme cards: they run to the screen's edges.
        val side = Modifier.padding(horizontal = Safe.horizontal)

        val grow = expandVertically(motion(), expandFrom = Alignment.Bottom) + fadeIn(motion())
        val shrink = shrinkVertically(motion(), shrinkTowards = Alignment.Bottom) + fadeOut(motion())

        // One layout for both views: the banner is the full view without its extras. The bar and
        // the channel at the bottom left never move; opening the full view grows the cards in
        // above and fades the buttons in beside, so nothing on screen is rearranged.

        // Full view: the schedule as cards, growing in above everything else.
        AnimatedVisibility(controls && programme != null, enter = grow, exit = shrink) {
            if (programme != null) {
                ProgrammeRail(
                    channel, programme, programmes, now, canReplay = config.catchup && channel.archiveDays > 0, onOpen = onOpenProgramme,
                    // Down leaves the row for the bar under it, or straight to Play.
                    down = if (hasBar) barFocus else playButton,
                    currentFocus = railEntry,
                )
            }
        }
        val badge = liveBadge(state.replayFrom != null, state.rewound, lag)
        ChannelLine(channel, badge, scrubAt, info, side)
        // Then the programme on now (one line), right above the bar.
        if (programme != null) {
            // Title, then how long is left in an accent pill (always the same colour).
            Row(side, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.px)) {
                Text(programme.title, style = Theme.type.h1, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (position in programme.start until programme.end) {
                    val left = programme.minutesLeft(position)
                    Pill(stringResource(CoreR.string.time_left, minutesLabel(left)), c.accentSoft, c.accent)
                }
            }
        }

        // The bar: how far the programme has got; in the full view on catch-up, the scrub bar
        // (a section of its own: Down always goes to Play).
        if (controls && hasBar) {
            RewindBar(
                programme, rewindMs, liveRewindMs, local, lag, past, stepSec * 1_000L, playback::position, playback::seekBar,
                side.fillMaxWidth().section(up = railEntry.takeIf { programme != null }, down = playButton).focusRequester(barFocus),
                onDraft = { scrubAt = it },
            )
        } else if (programme != null) {
            ProgrammeBar(programme.start, programme.end, position, now, past, side.fillMaxWidth())
        }

        // Bottom line: full view only (the banner stops at the bar, shorter).
        if (controls) PlayerControls(
            // Up from any button: the bar, or the current programme, never the card above it.
            side.fillMaxWidth().section(
                up = when {
                    hasBar -> barFocus
                    programme != null -> railEntry
                    else -> null
                },
            ),
            channel, programme, behind = badge != LiveBadge.LIVE, paused = state.paused,
            canRewind = canRewind, stepSec = stepSec, playButton = playButton,
            onPictureSize = onPictureSize, onOpenTracks = onOpenTracks,
            layout = layout, onLayout = onLayout, onMenu = onMenu, extra = extra, onChannels = onChannels,
        )
    }
}
