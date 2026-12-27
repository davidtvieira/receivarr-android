package tv.receivarr.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import tv.receivarr.app.core.ui.Logo
import tv.receivarr.app.core.ui.drawLogo
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** The logo at [size] design px, in the accent colour picked in Settings. */
@Composable
fun LogoMark(size: Int = 44, modifier: Modifier = Modifier) {
    val accent = Theme.colors.accent
    Canvas(modifier.size(size.px)) {
        drawLogo(accent, unit = this.size.width / Logo.BOX)
    }
}
