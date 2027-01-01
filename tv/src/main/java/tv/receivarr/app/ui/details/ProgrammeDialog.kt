package tv.receivarr.app.ui.details

import tv.receivarr.app.core.thumbnail.picture
import tv.receivarr.app.core.ui.cleanDescription
import tv.receivarr.app.core.ui.episodeParts
import tv.receivarr.app.core.ui.durationLabel
import tv.receivarr.app.core.ui.minutesLabel
import tv.receivarr.app.core.ui.dayLabel
import tv.receivarr.app.core.ui.rememberNow
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.core.R as CoreR
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.AiringState
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.model.state
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.ui.components.ChannelLogo
import tv.receivarr.app.ui.components.Pill
import tv.receivarr.app.ui.components.ProgrammeImage
import tv.receivarr.app.ui.components.ProgressBar
import tv.receivarr.app.core.ui.SecondaryButton
import tv.receivarr.app.ui.components.SidePanel
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/**
 * Programme details, in its own window so focus returns to whatever opened it.
 * Picture on top fading into the dialog, channel and state, title, episode, when,
 * genres, description, then the actions (first one focused).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgrammeDialog(
    airing: Airing,
    catchup: Boolean,
    /** Open the channel, live. */
    onWatch: () -> Unit,
    /** Watch a past programme, from this far after its start. */
    onReplay: (offsetMs: Long) -> Unit,
    onDismiss: () -> Unit,
    extraActions: @Composable () -> Unit = {},
    /** It is what is being watched: no Watch button. */
    watching: Boolean = false,
    /** Its channel is already on, live: no Watch channel button. */
    onLive: Boolean = false,
) {
    val now by rememberNow(15_000)
    val p = airing.programme
    val picture = p.picture
    val state = airing.state(now, catchup)
    val firstAction = rememberFocusWhenShown()
    val c = Theme.colors

    SidePanel(onDismiss, width = 780, scroll = false) {
        val description = cleanDescription(p)
        // "Show more": the full description takes the panel, Up/Down scroll it, Back returns.
        var reading by remember { mutableStateOf(false) }
        BackHandler(enabled = reading) { reading = false }
        if (picture != null && !reading) {
            // The picture, with the channel at its bottom left over the fade.
            Box(Modifier.fillMaxWidth().aspectRatio(2.6f)) {
                ProgrammeImage(picture, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to c.surface)))
                ChannelLine(airing, Modifier.align(Alignment.BottomStart).padding(start = 48.px, bottom = 12.px))
            }
        }
        if (reading) {
            FullDescription(p.title, description, Modifier.weight(1f))
            return@SidePanel
        }
        // Minimal, in reading order: title; when (state, day, time, length) on one quiet line;
        // tags (season and episode first, then genres); the summary last, so nothing above it
        // moves with its length.
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 48.px)
                .padding(top = if (picture != null) 8.px else 56.px, bottom = 24.px),
            verticalArrangement = Arrangement.spacedBy(18.px),
        ) {
            if (picture == null) ChannelLine(airing)
            Text(p.title, style = Theme.type.h2, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
                StatePill(state)
                Text(
                    listOf(dayLabel(p.start, LocalConfiguration.current.locales[0]), timeRange(p.start, p.end), durationLabel(p.durationMs))
                        .joinToString("  ·  "),
                    style = Theme.type.body, color = c.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (state == AiringState.LIVE) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
                    ProgressBar(p.progress(now), Modifier.weight(1f), height = 5)
                    Text(stringResource(CoreR.string.time_left, minutesLabel(p.minutesLeft(now))), style = Theme.type.body, color = c.textDim)
                }
            }
            val episode = episodeParts(p.episode)
            val genres = p.categories.distinctBy { it.trim().lowercase() }
            if (episode.isNotEmpty() || genres.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
                    episode.forEach { Pill(it, c.accentSoft, c.accent) }
                    genres.forEach { Pill(it, c.tint, c.textDim) }
                }
            }
            // The summary takes all the room left; Show more only when even that isn't enough.
            if (description.isNotBlank()) Summary(description, onMore = { reading = true }, Modifier.weight(1f))
        }
        // Actions side by side (wrapping if they don't fit); the first takes the focus. No Close: Back closes.
        FlowRow(
            Modifier.fillMaxWidth().focusRequester(firstAction).focusGroup()
                .padding(horizontal = 48.px).padding(top = 12.px, bottom = 48.px),
            horizontalArrangement = Arrangement.spacedBy(14.px),
            verticalArrangement = Arrangement.spacedBy(14.px),
        ) {
            val first = Modifier
            when (state) {
                AiringState.LIVE -> if (!watching) ActionButton(stringResource(CoreR.string.watch), onWatch, icon = Icons.Filled.PlayArrow, modifier = first)
                AiringState.REPLAY -> if (!watching) WatchChoice(p, now, first, onReplay)
                AiringState.ENDED -> {
                    // Over and not watchable: no Watch button, just why.
                    val ch = airing.channel
                    val why = when {
                        !catchup -> stringResource(CoreR.string.replay_off)
                        !ch.hasArchive -> stringResource(CoreR.string.replay_no_catchup)
                        else -> pluralStringResource(CoreR.plurals.replay_too_old, ch.archiveDays, ch.archiveDays)
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(Radii.control).background(Theme.colors.tint).padding(horizontal = 18.px, vertical = 14.px),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.px),
                    ) {
                        Icon(Icons.Outlined.Info, null, tint = Theme.colors.textDim, modifier = Modifier.size(24.px))
                        Text(why, style = Theme.type.body, color = Theme.colors.textDim)
                    }
                }
                AiringState.UPCOMING -> {}
            }
            extraActions()
            // Not on now: its channel can still be opened.
            if (state != AiringState.LIVE && !onLive) SecondaryButton(stringResource(CoreR.string.watch_channel), onWatch, icon = Icons.Outlined.LiveTv)
        }
    }
}

/** The summary in a few lines; when it doesn't fit, Show more opens it whole. */
@Composable
private fun Summary(text: String, onMore: () -> Unit, modifier: Modifier = Modifier) {
    var overflows by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.px)) {
        Text(
            text, style = Theme.type.body, color = Theme.colors.textDim,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { overflows = it.hasVisualOverflow },
            modifier = Modifier.weight(1f, fill = false),
        )
        if (overflows) SecondaryButton(stringResource(CoreR.string.show_more), onMore, icon = Icons.Outlined.ExpandMore)
    }
}

/** The whole description, scrolled with Up/Down (it takes the focus); Back goes back. */
@Composable
private fun FullDescription(title: String, text: String, modifier: Modifier) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(modifier.fillMaxWidth().padding(56.px), verticalArrangement = Arrangement.spacedBy(24.px)) {
        Text(title, style = Theme.type.h2, color = Theme.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .focusRequester(focus)
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionDown -> { scope.launch { scroll.animateScrollBy(300f, motion()) }; true }
                        Key.DirectionUp -> { scope.launch { scroll.animateScrollBy(-300f, motion()) }; true }
                        else -> false
                    }
                }
                .focusable()
                .verticalScroll(scroll),
        ) {
            Text(text, style = Theme.type.body, color = Theme.colors.textDim)
        }
    }
}

@Composable
private fun StatePill(state: AiringState) {
    val c = Theme.colors
    when (state) {
        AiringState.LIVE -> Pill(stringResource(CoreR.string.pill_live), c.danger.copy(alpha = 0.18f), c.danger, dot = c.danger)
        AiringState.UPCOMING -> Pill(stringResource(CoreR.string.pill_upcoming), c.accentSoft, c.accent)
        AiringState.REPLAY -> Pill(stringResource(CoreR.string.pill_replay), c.accentSoft, c.accent)
        AiringState.ENDED -> Pill(stringResource(CoreR.string.pill_ended), c.tint, c.muted)
    }
}

/** The channel: its logo (its name only when there's no logo), quietly. */
@Composable
private fun ChannelLine(airing: Airing, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
        ChannelLogo(airing.channel, Modifier.size(120.px, 64.px), initialsStyle = Theme.type.body, nameFallback = true)
    }
}
