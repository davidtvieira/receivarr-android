package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.core.ui.PillButton
import tv.receivarr.app.core.ui.ButtonKind
import tv.receivarr.app.core.ui.RoundButton
import tv.receivarr.app.core.ui.Chip
import tv.receivarr.app.core.ui.ColorDot
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tv.receivarr.app.core.ui.Spinner
import tv.receivarr.core.R as CoreR

/** A small label on a rounded ground: LIVE, a genre, a recording's state. */
@Composable
fun Pill(text: String, background: Color = Theme.colors.tint, color: Color = Theme.colors.textDim) {
    Surface(color = background, contentColor = color, shape = CircleShape) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium)
    }
}

/** A small upper-case title over a group of rows. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text.uppercase(), modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    style = MaterialTheme.typography.labelMedium, color = Theme.colors.muted,
)

/** A rounded card holding rows, as the TV's settings groups. */
@Composable
fun Group(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp), color = Theme.colors.surface, shape = MaterialTheme.shapes.large) {
        Column { content() }
    }
}

/** A name with a description under it and a control at the right. */
@Composable
fun SettingRow(
    title: String, description: String = "", onClick: (() -> Unit)? = null, details: (@Composable () -> Unit)? = null, control: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description.isNotEmpty()) Text(description, style = MaterialTheme.typography.bodySmall, color = Theme.colors.muted)
            details?.invoke()
        }
        control()
    }
}

@Composable
fun SwitchRow(title: String, description: String, on: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) =
    SettingRow(title, description) { Switch(on, onChange, enabled = enabled) }

/** The search box: a soft rounded field with a magnifier, and a button to clear it. */
@Composable
fun SearchField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, onSearch: () -> Unit = {},
) {
    val c = Theme.colors
    val focus = LocalFocusManager.current
    BasicTextField(
        value, onChange, modifier.height(48.dp),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text),
        cursorBrush = SolidColor(c.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch(); focus.clearFocus() }),
        decorationBox = { field ->
            Row(Modifier.clip(CircleShape).background(c.surface).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = c.muted)
                Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    if (value.isEmpty()) Text(hint, color = c.muted, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                if (value.isNotEmpty()) RoundButton(Icons.Outlined.Close, stringResource(tv.receivarr.mobile.R.string.clear), { onChange("") }, tint = c.muted, iconSize = 20.dp)
            }
        },
    )
}

/** A soft rounded button showing the current value, which opens the list of choices with that one ticked. */
@Composable
fun <T> Picker(value: T, options: List<T>, label: @Composable (T) -> String, onSelect: (T) -> Unit, dot: ((T) -> Color)? = null, modifier: Modifier = Modifier) {
    val c = Theme.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(
            label(value), false, { open = true }, modifier.height(48.dp),
            trailing = Icons.Outlined.KeyboardArrowDown, dot = dot?.invoke(value),
        )
        DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large, containerColor = c.surface) {
            for (option in options) {
                DropdownMenuItem(
                    { Text(label(option)) }, { open = false; onSelect(option) },
                    leadingIcon = dot?.let { colour -> { ColorDot(colour(option)) } },
                    trailingIcon = if (option != value) null else {
                        { Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = c.accent) }
                    },
                )
            }
        }
    }
}

/** A question before something that can't be taken back; [danger] paints its button red. */
@Composable
fun Confirm(
    title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, dismiss: String = stringResource(CoreR.string.cancel),
    danger: Boolean = false, icon: ImageVector = Icons.Outlined.Check,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { WindowBars(); Text(title) },
        text = { Text(message) },
        confirmButton = { PillButton(confirm, onConfirm, icon, kind = if (danger) ButtonKind.DANGER else ButtonKind.ACTION) },
        dismissButton = { CancelButton(dismiss, onDismiss, Icons.Outlined.Close) },
    )
}

/** The app's loading animation, as on the TV, in the accent colour. */
@Composable
fun Loader(modifier: Modifier = Modifier, size: Dp = 48.dp) = Spinner(Theme.colors.accent, size, modifier)
