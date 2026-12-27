package tv.receivarr.app.ui.player

import androidx.tv.material3.Icon
import androidx.compose.ui.BiasAlignment
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.player.Multiview
import tv.receivarr.app.core.player.MultiviewState
import tv.receivarr.app.core.player.MvLayout
import tv.receivarr.app.core.data.PictureSize
import tv.receivarr.app.ui.components.ChannelLogo
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** The screens of a Multiview layout; the active one (heard, steered) has an accent frame. */
@Composable
fun MultiviewScreens(mv: Multiview, state: MultiviewState, main: Channel?, size: PictureSize) {
    val channels = listOf(main) + state.extras
    @Composable
    fun Screen(place: Int, modifier: Modifier, overlay: Boolean = false, main: Boolean = false) {
        val i = state.screenAt(place)
        // Fewer streams than the layout has places: the rest stay blank.
        if (i >= channels.size) return Box(modifier)
        val active = state.active == i
        Box(
            modifier
                .clip(Radii.control)
                // Behind picture-in-picture the picture is drawn below this, which must not cover it.
                .then(if (main) Modifier else Modifier.background(Color(0xFF1F1F23)))
                .border(3.px, if (active) Theme.colors.accent else Color(0x33F4F4F5), Radii.control),
        ) {
            val ch = channels.getOrNull(i)
            if (ch == null) {
                Text(stringResource(CoreR.string.mv_empty), style = Theme.type.body, color = Color(0xFFA1A1AA), modifier = Modifier.align(Alignment.Center))
            } else {
                // The view belongs to the place, not the stream: a swap only hands it the other one.
                if (!main) VideoSurface(size, mv.player(i), overlay)
                ChannelLogo(ch, Modifier.align(Alignment.TopStart).padding(12.px).size(64.px, 36.px))
                // The one being heard.
                if (active) Icon(
                    Icons.AutoMirrored.Filled.VolumeUp, stringResource(CoreR.string.mv_audio),
                    Modifier.align(Alignment.TopEnd).padding(12.px).background(Theme.colors.accent, CircleShape).padding(8.px).size(24.px),
                    tint = Theme.colors.onAccent,
                )
            }
        }
    }
    @Composable
    fun RowScope.Half(i: Int) = Screen(i, Modifier.weight(1f).aspectRatio(16 / 9f))

    // Alone or behind the small window, the full-screen picture is this one view, so closing it is seamless.
    if (state.layout == MvLayout.SINGLE || state.layout == MvLayout.PIP) {
        VideoSurface(size, mv.player(if (state.layout == MvLayout.PIP) state.screenAt(0) else 0))
    }
    when (state.layout) {
        MvLayout.SINGLE -> {}
        MvLayout.PIP -> Box(Modifier.fillMaxSize()) {
            Screen(0, Modifier.fillMaxSize(), main = true)
            val corner = BiasAlignment(if (state.corner % 2 == 0) -1f else 1f, if (state.corner < 2) -1f else 1f)
            Screen(1, Modifier.align(corner).padding(40.px).size(400.px, 225.px), overlay = true)
        }
        MvLayout.ROW -> Row(Modifier.fillMaxSize().padding(16.px), Arrangement.spacedBy(16.px), Alignment.CenterVertically) {
            Half(0); Half(1)
        }
        MvLayout.COLUMN -> Column(Modifier.fillMaxSize().padding(16.px), Arrangement.spacedBy(16.px), Alignment.CenterHorizontally) {
            Screen(0, Modifier.weight(1f).aspectRatio(16 / 9f))
            Screen(1, Modifier.weight(1f).aspectRatio(16 / 9f))
        }
        MvLayout.GRID -> Column(Modifier.fillMaxSize().padding(16.px), Arrangement.spacedBy(16.px), Alignment.CenterHorizontally) {
            for (r in 0..1) {
                Row(Modifier.weight(1f).aspectRatio(32 / 9f), Arrangement.spacedBy(16.px)) {
                    Screen(r * 2, Modifier.weight(1f).fillMaxHeight())
                    Screen(r * 2 + 1, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}
