package tv.receivarr.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** What a dialog is about, in a tinted box: its name, and one line of detail under it. */
@Composable
fun SubjectBox(title: String, detail: String?) {
    Column(
        Modifier.fillMaxWidth().clip(Radii.control).background(Theme.colors.tint).padding(horizontal = 20.px, vertical = 14.px),
        verticalArrangement = Arrangement.spacedBy(2.px),
    ) {
        Text(title, style = Theme.type.body.copy(fontWeight = FontWeight.SemiBold), color = Theme.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        detail?.let { Text(it, style = Theme.type.body, color = Theme.colors.muted, maxLines = 1) }
    }
}

/** Something that failed to play: the sentence, the technical reason, and what can be done. */
@Composable
fun ErrorCard(message: String, detail: String?, modifier: Modifier = Modifier, actions: (@Composable RowScope.() -> Unit)? = null) {
    Column(
        modifier.widthIn(max = 900.px).clip(Radii.card).background(Theme.colors.surface.copy(alpha = 0.92f)).padding(32.px),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Text(message, style = Theme.type.body, color = Theme.colors.text, textAlign = TextAlign.Center)
        detail?.let { Text(it, style = Theme.type.body, color = Theme.colors.muted, textAlign = TextAlign.Center) }
        actions?.let { Row(horizontalArrangement = Arrangement.spacedBy(14.px), content = it) }
    }
}
