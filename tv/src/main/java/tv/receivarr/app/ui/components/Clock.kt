package tv.receivarr.app.ui.components

import tv.receivarr.app.core.ui.rememberNow
import tv.receivarr.app.core.ui.hhmm
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.tv.material3.Text
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** How far a [Clock]'s soft ground reaches beside the time, in design px. */
const val CLOCK_GROUND = 16

/** The time of day, for a top right corner. [backed]: on a soft ground, to read over pictures. */
@Composable
fun Clock(modifier: Modifier = Modifier, backed: Boolean = false) {
    val now by rememberNow(60_000)
    val c = Theme.colors
    Text(
        hhmm(now), style = Theme.type.h3, color = c.text,
        modifier = if (backed) modifier.clip(Radii.pill).background(c.bg.copy(alpha = 0.7f)).padding(horizontal = CLOCK_GROUND.px, vertical = 5.px) else modifier,
    )
}
