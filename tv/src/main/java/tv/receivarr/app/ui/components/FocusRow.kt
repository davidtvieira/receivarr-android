package tv.receivarr.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme

/** Focused controls: near-white on the dark theme, near-black on the light one (never pure). */
val FOCUS_FILL: Color @Composable get() = Theme.colors.focus
val FOCUS_CONTENT: Color @Composable get() = Theme.colors.onFocus

/** A row of a list or menu: fills when focused, without growing. */
@Composable
fun FocusRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: Color = Color.Transparent,
    shape: Shape = Radii.control,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container, focusedContainerColor = FOCUS_FILL,
            contentColor = Theme.colors.text, focusedContentColor = FOCUS_CONTENT,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) { content() }
}
