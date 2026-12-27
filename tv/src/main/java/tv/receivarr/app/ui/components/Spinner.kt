package tv.receivarr.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px
import tv.receivarr.app.core.ui.Spinner as SharedSpinner

/** The app's loading animation, in the accent colour; [size] in design px. */
@Composable
fun Spinner(modifier: Modifier = Modifier, size: Int = 80) = SharedSpinner(Theme.colors.accent, size.px, modifier)
