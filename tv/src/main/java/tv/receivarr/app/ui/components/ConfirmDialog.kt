package tv.receivarr.app.ui.components

import tv.receivarr.app.core.ui.ButtonKind
import tv.receivarr.app.core.ui.PillButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.tv.material3.Text
import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.dialogs.AppDialog
import tv.receivarr.app.ui.dialogs.CenterModal
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * A yes/no question in its own window. Focus starts on [dismiss], so a stray OK never
 * confirms; Back also dismisses. [danger] paints the confirm button red.
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    dismiss: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    /** A centred modal; false opens it as a side panel. */
    modal: Boolean = true,
    /** What it's about (e.g. a programme), shown on its own under the title; [detail] under it. */
    subject: String? = null,
    detail: String? = null,
    /** Icons on the two buttons (every button has one). */
    confirmIcon: ImageVector = Icons.Outlined.Check,
    dismissIcon: ImageVector = Icons.Outlined.Close,
) {
    val stay = rememberFocusWhenShown()
    val frame: @Composable (@Composable ColumnScope.() -> Unit) -> Unit =
        if (modal) { body -> CenterModal(onDismiss, 760, body) } else { body -> AppDialog(onDismiss, 760, body) }
    frame {
        // In a side panel, close it the animated way; a modal just goes.
        val close = (if (modal) null else LocalPanelClose.current) ?: onDismiss
        Text(title, style = Theme.type.h2, color = Theme.colors.text)
        if (subject != null) SubjectBox(subject, detail)
        Text(message, style = Theme.type.body, color = Theme.colors.muted)
        Row(
            Modifier.fillMaxWidth().padding(top = 20.px),
            horizontalArrangement = Arrangement.spacedBy(16.px, Alignment.End),
        ) {
            CancelButton(dismiss, close, icon = dismissIcon, modifier = Modifier.focusRequester(stay))
            PillButton(confirm, onConfirm, kind = if (danger) ButtonKind.DANGER else ButtonKind.ACTION, icon = confirmIcon)
        }
    }
}
