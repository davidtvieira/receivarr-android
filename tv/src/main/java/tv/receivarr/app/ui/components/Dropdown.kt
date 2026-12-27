package tv.receivarr.app.ui.components

import tv.receivarr.app.core.ui.ColorDot
import tv.receivarr.app.core.ui.Chip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.TvScale
import tv.receivarr.app.ui.theme.px

/**
 * A pill showing the current choice; OK opens a menu under it. The chosen option starts
 * focused, OK picks, Back closes.
 */
@Composable
fun <T> Dropdown(
    value: T,
    options: List<T>,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** A colour dot before each option (and the current one), e.g. for colour choices. */
    dot: ((T) -> Color)? = null,
    /** Off: the current choice shows faded and the menu can't open. */
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    val button = remember { FocusRequester() }
    Box(modifier) {
        Chip(label(value), selected = false, onClick = { open = true }, modifier = Modifier.focusRequester(button), trailing = Icons.Outlined.KeyboardArrowDown, dot = dot?.invoke(value), enabled = enabled)
        if (open) {
            val chosen = rememberFocusWhenShown()
            fun close() {
                open = false
                button.requestFocus()
            }
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, 0),
                onDismissRequest = ::close,
                properties = PopupProperties(focusable = true),
            ) {
                TvScale {
                    Column(
                        // Long lists (e.g. channel groups) scroll; the focused option stays in view.
                        Modifier.padding(top = 60.px).widthIn(min = 220.px).heightIn(max = 720.px).shadow(16.px, Radii.card).clip(Radii.card)
                            .background(Theme.colors.surface).verticalScroll(rememberScrollState()).padding(8.px),
                        verticalArrangement = Arrangement.spacedBy(4.px),
                    ) {
                        options.forEach { o ->
                            FocusRow(
                                onClick = { onSelect(o); close() },
                                modifier = if (o == value) Modifier.focusRequester(chosen) else Modifier,
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 18.px, vertical = 12.px),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.px),
                                ) {
                                    dot?.let { ColorDot(it(o)) }
                                    Text(label(o), style = Theme.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(min = 180.px, max = 420.px))
                                    Box(Modifier.size(24.px)) { if (o == value) Icon(Icons.Outlined.Check, null) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
