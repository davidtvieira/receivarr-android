package tv.receivarr.app.ui.home

import tv.receivarr.app.core.thumbnail.picture
import tv.receivarr.app.core.ui.minutesLabel
import tv.receivarr.app.core.ui.timeRange
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.core.R as CoreR
import tv.receivarr.app.core.screen.Hero
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import tv.receivarr.app.core.data.PictureSize
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.player.PlayStatus
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.ui.components.ChannelLogo
import tv.receivarr.app.ui.components.ProgrammeImage
import tv.receivarr.app.ui.components.ProgressBar
import tv.receivarr.app.core.ui.SecondaryButton
import tv.receivarr.app.core.ui.channelGradient
import tv.receivarr.app.ui.player.VideoSurface
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/**
 * The big card: picture on the right fading into the page, programme details
 * and Watch / More info at the bottom left. The card itself isn't focusable.
 */
@Composable
fun HeroCard(
    hero: Hero,
    now: Long,
    onWatch: (Airing) -> Unit,
    onInfo: (Airing) -> Unit,
    watchButton: FocusRequester,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    down: FocusRequester? = null,
    /** Ver / Mais informação; off when the rows below are where focus lives. */
    buttons: Boolean = true,
    /** The channel whose live preview is on (muted, in place of the picture once it plays). */
    previewing: String? = null,
) {
    val bg = Theme.colors.bg
    val playback = appContainer.playback
    val pstate by playback.state.collectAsState()
    Box(modifier.fillMaxWidth()) {
        AnimatedContent(
            targetState = (hero as? Hero.Show)?.airing,
            transitionSpec = { fadeIn(motion()) togetherWith fadeOut(motion()) },
            contentKey = { it?.programme?.start to it?.channel?.id },
            modifier = Modifier.fillMaxSize(),
            label = "hero-picture",
        ) { airing ->
            Box(Modifier.fillMaxSize()) {
                if (airing != null) {
                    Box(Modifier.align(Alignment.TopEnd).fillMaxHeight().aspectRatio(16f / 9f)) {
                        val picture = airing.programme.picture
                        if (picture != null) {
                            ProgrammeImage(picture, Modifier.fillMaxSize())
                        } else {
                            Box(Modifier.fillMaxSize().background(channelGradient(airing.channel)))
                        }
                        // Live preview: fades in over the picture once the stream is playing.
                        if (previewing == airing.channel.id && pstate.preview && pstate.channel?.id == previewing) {
                            val shown by animateFloatAsState(if (pstate.status == PlayStatus.Playing) 1f else 0f, motion(), label = "preview")
                            VideoSurface(PictureSize.FILL, playback.player, texture = true, modifier = Modifier.fillMaxSize().alpha(shown))
                        }
                        // Fade into the page to the left and at the bottom.
                        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(*easedFade(bg, from = 0f, to = 0.95f, solid = 0.12f))))
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*easedFade(bg, from = 1f, to = 0.35f, solid = 0.02f))))
                        // Hides the hairline seam where the picture's box starts.
                        Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(4.px).background(bg))
                    }
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomStart).padding(start = Safe.horizontal, bottom = 30.px).width(720.px),
            verticalArrangement = Arrangement.spacedBy(14.px),
        ) {
            when (hero) {
                is Hero.Welcome -> {
                    Text(stringResource(CoreR.string.home_welcome_title), style = Theme.type.display, color = Theme.colors.text)
                    Text(pluralStringResource(CoreR.plurals.home_welcome_sub, hero.channelCount, hero.channelCount), style = Theme.type.body, color = Theme.colors.textDim)
                }
                is Hero.Show -> HeroDetails(hero.airing, now, onWatch, onInfo, watchButton, compact, down, buttons)
            }
        }
    }
}

@Composable
private fun HeroDetails(
    a: Airing,
    now: Long,
    onWatch: (Airing) -> Unit,
    onInfo: (Airing) -> Unit,
    watchButton: FocusRequester,
    compact: Boolean,
    down: FocusRequester?,
    buttons: Boolean,
) {
    val c = Theme.colors
    val p = a.programme
    ChannelLogo(a.channel, Modifier.size(64.px, 32.px), nameFallback = true)
    Text(p.title, style = Theme.type.h1, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
        if (p.isLive(now)) {
            Text(timeRange(p.start, p.end), style = Theme.type.body, color = c.textDim)
            ProgressBar(p.progress(now), Modifier.width(140.px), height = 4)
            Text(stringResource(CoreR.string.time_left, minutesLabel(p.minutesLeft(now))), style = Theme.type.body, color = c.textDim)
        } else {
            Text(stringResource(CoreR.string.today_at, "${hhmm(p.start)} – ${hhmm(p.end)}"), style = Theme.type.body, color = c.textDim)
        }
    }
    // Compact (focus in the rows): no description, so the rows get the room.
    // Two lines are always kept for it, so nothing above moves with its length.
    if (!compact) {
        Text(p.description, style = Theme.type.body, color = c.textDim, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(760.px))
    }
    val shown by animateFloatAsState(if (compact || !buttons) 0f else 1f, motion(), label = "heroButtons")
    // Compact (browsing the rows): the buttons fold away but stay focusable, so Up from the
    // rows still reaches them and the hero opens back up. Long-press a card for its options.
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.px),
        modifier = Modifier.foldAway(shown),
    ) {
        // Down from either button goes to the first row of cards.
        val toRows = Modifier.focusProperties { if (down != null) this.down = down }
        ActionButton(stringResource(CoreR.string.watch), { onWatch(a) }, icon = Icons.Filled.PlayArrow, modifier = Modifier.focusRequester(watchButton).then(toRows))
        SecondaryButton(stringResource(CoreR.string.more_info), { onInfo(a) }, icon = Icons.Outlined.Info, modifier = toRows)
    }
}

/** Fades and folds the element's height with [shown] (0..1), keeping it in the layout and focusable. */
private fun Modifier.foldAway(shown: Float) = this
    .alpha(shown)
    .layout { m, c ->
        val p = m.measure(c)
        val top = (8.px.roundToPx() * shown).toInt()
        layout(p.width, top + (p.height * shown).toInt()) { p.place(0, top) }
    }

/**
 * A fade from [bg] to clear built from many stops on a smooth curve (smoothstep, no straight
 * segments), so it eases out with no visible end or band. Runs from position [from] (solid [bg]
 * for the first [solid] of the way) to position [to] (clear); [from] > [to] runs backwards
 * (for a fade that is solid at the end, as at the bottom).
 */
private fun easedFade(bg: Color, from: Float, to: Float, solid: Float): Array<Pair<Float, Color>> {
    val steps = 24
    return Array(steps + 1) { i ->
        val t = i / steps.toFloat()
        // 1 at the start of the fade (solid), 0 at its end (clear), eased.
        val k = (1f - ((t - solid) / (1f - solid)).coerceIn(0f, 1f))
        val alpha = k * k * (3f - 2f * k)
        (from + (to - from) * t) to bg.copy(alpha = alpha)
    }.sortedBy { it.first }.toTypedArray()
}
