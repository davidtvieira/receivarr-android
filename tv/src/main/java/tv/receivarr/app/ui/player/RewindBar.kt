package tv.receivarr.app.ui.player

import tv.receivarr.core.R as CoreR
import tv.receivarr.app.core.ui.rewindTrack
import tv.receivarr.app.core.player.behindLabel
import tv.receivarr.app.core.player.LocalRewind
import tv.receivarr.app.core.model.Programme
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import tv.receivarr.app.core.ui.hhmm
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.receivarr.app.core.player.barSpan
import tv.receivarr.app.core.util.MINUTE_MS
import tv.receivarr.app.ui.components.FOCUS_FILL
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * Rewind bar, as the web player's scrub bar: the programme, or up to live when there is none to go by ([barSpan]).
 * Focused, Left/Right move a marker by the step from Settings (5× when held)
 * and OK plays from there; nothing seeks before OK. [onDraft] reports the time the
 * marker stands for while it's moved (null: none), so the banner can show where OK would go.
 */
@Composable
fun RewindBar(
    programme: Programme?, windowMs: Long, liveWindowMs: Long, local: LocalRewind?, lag: Long, past: Boolean, stepMs: Long, position: () -> Long,
    onSeek: (at: Long, now: Long) -> Unit, modifier: Modifier = Modifier, onDraft: (Long?) -> Unit = {},
) {
    val c = Theme.colors
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pos by remember { mutableLongStateOf(position()) }
    var draft by remember { mutableStateOf<Long?>(null) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            pos = position()
            delay(1_000)
        }
    }
    // Scrubbing stays inside what can be gone back to, and never past now.
    val (start, end, low, archive) = barSpan(programme, windowMs, liveWindowMs, local?.wantMs ?: 0, local?.keptMs ?: 0, pos, now)
    val span = (end - start).coerceAtLeast(1L)
    val min = minOf(low, now)
    val at = (draft ?: if (lag > 0) now - lag else pos).coerceIn(min, now)
    LaunchedEffect(draft) { onDraft(draft?.let { it.coerceIn(min, now) }) }
    val behind = draft?.let { now - it } ?: if (lag > 0) lag else (now - pos)
    val atLive = behind < if (draft != null || lag > 0) 1_000 else MINUTE_MS

    val fill = if (focused) FOCUS_FILL else c.accent
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.px)) {
        Text(if (archive) hhmm(start) else behindLabel(span), style = Theme.type.body, color = c.textDim)
        Surface(
            onClick = { draft?.let { onSeek(it, now) }; draft = null },
            modifier = Modifier.weight(1f).height(36.px)
                .onFocusChanged { focused = it.isFocused; if (!it.isFocused) draft = null }
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    // Held: five steps at a time.
                    val step = if (e.nativeKeyEvent.repeatCount > 3) 5 * stepMs else stepMs
                    when (e.key) {
                        Key.DirectionLeft -> { draft = ((draft ?: at) - step).coerceIn(min, now); true }
                        Key.DirectionRight -> { draft = ((draft ?: at) + step).coerceIn(min, now); true }
                        else -> false
                    }
                },
            shape = ClickableSurfaceDefaults.shape(Radii.pill),
            colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        ) {
            // Inset by half the focused dot so it is never cut at the ends.
            BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 10.px), contentAlignment = Alignment.CenterStart) {
                fun share(t: Long) = ((t - start).toFloat() / span).coerceIn(0f, 1f)
                val frac = share(at)
                val track = if (focused) 10.px else 6.px
                Canvas(Modifier.fillMaxWidth().height(track)) {
                    rewindTrack(frac, share(now), accent = fill, track = c.text.copy(alpha = 0.22f), height = size.height)
                }
                val dot = if (focused) 20.px else 12.px
                Box(Modifier.offset(x = maxWidth * frac - dot / 2).size(dot).clip(CircleShape).background(c.text))
            }
        }
        Text(
            when {
                // A past programme is not behind live: its end, or where the marker is.
                past && archive -> hhmm(draft ?: end)
                !atLive -> behindLabel(behind)
                else -> if (archive) hhmm(end) else stringResource(CoreR.string.pill_live)
            },
            style = Theme.type.body, color = if (!atLive) c.text else c.textDim,
            modifier = Modifier.width(END_LABEL.px), maxLines = 1,
        )
    }
}

/**
 * The same bar with nothing to go back in, or in the banner: the programme, how far in the picture is ([at]) and how
 * far behind live, no marker and nothing to focus or scrub.
 */
@Composable
fun ProgrammeBar(start: Long, end: Long, at: Long, now: Long, past: Boolean, modifier: Modifier = Modifier) {
    val c = Theme.colors
    fun share(t: Long) = if (end > start) ((t - start).toFloat() / (end - start)).coerceIn(0f, 1f) else 0f
    val behind = !past && now - at >= 2_000
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.px)) {
        Text(hhmm(start), style = Theme.type.body, color = c.textDim)
        Box(Modifier.weight(1f).height(36.px).padding(horizontal = 10.px), contentAlignment = Alignment.CenterStart) {
            Canvas(Modifier.fillMaxWidth().height(6.px)) {
                rewindTrack(share(at), share(now), accent = c.accent, track = c.text.copy(alpha = 0.22f), height = size.height)
            }
        }
        Text(
            if (behind) behindLabel(now - at) else hhmm(end), style = Theme.type.body, color = if (behind) c.text else c.textDim, maxLines = 1, modifier = Modifier.width(END_LABEL.px),
        )
    }
}

/** Both bars keep the same end label width, so the bar never changes length between views. */
private const val END_LABEL = 160
