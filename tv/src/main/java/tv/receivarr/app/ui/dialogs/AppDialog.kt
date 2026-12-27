package tv.receivarr.app.ui.dialogs

import tv.receivarr.app.ui.components.firstFocus
import tv.receivarr.app.ui.components.SidePanel
import tv.receivarr.app.ui.theme.TvDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.Text
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** A side panel (see [SidePanel]) with the standard padding and spacing. */
@Composable
fun AppDialog(onDismiss: () -> Unit, width: Int = 900, content: @Composable ColumnScope.() -> Unit) {
    SidePanel(onDismiss, width) {
        Column(Modifier.padding(56.px), verticalArrangement = Arrangement.spacedBy(20.px), content = content)
    }
}

/**
 * A centred card over the dimmed screen: for small menus and questions (Record, PIN, confirms, the
 * recording conflict). Side panels are only for long content: programme details, lists, tracks, About.
 */
@Composable
fun CenterModal(onDismiss: () -> Unit, width: Int = 900, content: @Composable ColumnScope.() -> Unit) {
    TvDialog(onDismiss) {
        Box(Modifier.fillMaxSize().background(Color(0x990A0B0D)), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width(width.px)
                    .clip(Radii.dialog)
                    .background(Theme.colors.surface)
                    .border(1.px, Theme.colors.border, Radii.dialog)
                    .firstFocus()
                    .padding(48.px),
                verticalArrangement = Arrangement.spacedBy(20.px),
                content = content,
            )
        }
    }
}

/** A section heading inside a dialog or settings page. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), style = Theme.type.label, color = Theme.colors.muted, modifier = modifier.padding(top = 8.px))

/** "Label ........ value" line. */
@Composable
fun InfoRow(label: String, value: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Theme.type.body, color = Theme.colors.textDim, modifier = Modifier.weight(1f))
        value()
    }
}

@Composable
fun InfoValue(text: String, color: Color = Theme.colors.text) = Text(text, style = Theme.type.body, color = color)
