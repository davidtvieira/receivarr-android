package tv.receivarr.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.tv.material3.Icon
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * Text field for the remote. Moving focus over it does nothing; OK starts
 * editing and opens the TV's keyboard; the keyboard's action or Back ends it.
 */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
    outer: FocusRequester = remember { FocusRequester() },
    /** Search-bar look: a pill with a magnifier in front. */
    search: Boolean = false,
    /** A coloured edge saying how it went (e.g. green: found, red: wrong); null for none. */
    outline: Color? = null,
    /** The first time it gets the focus, typing starts (the keyboard opens) without OK. */
    autoEdit: Boolean = false,
    /** Set to true to start typing here from outside: "Next" on the field before. */
    open: MutableState<Boolean>? = null,
) {
    val c = Theme.colors
    var editing by remember { mutableStateOf(false) }
    var autoDone by remember { mutableStateOf(!autoEdit) }
    val inner = remember { FocusRequester() }
    LaunchedEffect(editing) { if (editing) inner.requestFocus() }
    LaunchedEffect(open?.value) { if (open?.value == true) { open.value = false; editing = true } }

    fun stopEditing() {
        editing = false
        outer.requestFocus()
    }

    Column(modifier) {
        if (label.isNotEmpty()) Text(label, style = Theme.type.label, color = c.muted, modifier = Modifier.padding(start = 4.px, bottom = 8.px))
        Surface(
            onClick = { editing = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.px).focusRequester(outer)
                .onFocusChanged { if (it.isFocused && !autoDone) { autoDone = true; editing = true } },
            shape = ClickableSurfaceDefaults.shape(if (search) Radii.pill else Radii.control),
            colors = ClickableSurfaceDefaults.colors(containerColor = c.bg, focusedContainerColor = c.surfaceFocus),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(if (outline != null) 2.px else 1.px, outline ?: if (editing) c.accent else c.border)),
                // Focused: a thin accent line and a slightly lighter fill, not the thick focus ring.
                focusedBorder = Border(BorderStroke(2.px, outline ?: c.accent)),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        ) {
            Row(Modifier.padding(start = 18.px), verticalAlignment = Alignment.CenterVertically) {
            if (search) Icon(Icons.Outlined.Search, null, Modifier.size(24.px), tint = c.muted)
            Box(Modifier.fillMaxWidth().padding(start = if (search) 12.px else 0.px, end = 18.px, top = 14.px, bottom = 14.px), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty() && !editing) Text(placeholder, style = Theme.type.body, color = c.muted)
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = Theme.type.body.copy(color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (password) KeyboardType.Password else keyboardType,
                        imeAction = imeAction,
                        autoCorrectEnabled = false,
                    ),
                    keyboardActions = KeyboardActions(onAny = {
                        stopEditing()
                        onImeAction()
                    }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(inner)
                        .focusProperties { canFocus = editing }
                        .onFocusChanged { if (!it.isFocused && editing) editing = false }
                        .onPreviewKeyEvent {
                            if (it.key == Key.Back && editing) {
                                stopEditing()
                                true
                            } else {
                                false
                            }
                        },
                )
            }
            }
        }
    }
}
