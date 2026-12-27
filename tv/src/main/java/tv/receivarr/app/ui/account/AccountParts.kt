package tv.receivarr.app.ui.account

import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import tv.receivarr.app.core.ui.PasswordRetry
import tv.receivarr.app.core.ui.WarningButton
import tv.receivarr.app.core.util.DAY_MS
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** A summary tile: small caps title, a big bold value, a note under it. */
@Composable
internal fun StatCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxHeight().clip(Radii.card).background(Theme.colors.surface).padding(horizontal = 24.px, vertical = 20.px),
        verticalArrangement = Arrangement.spacedBy(6.px, Alignment.CenterVertically),
    ) {
        Text(title.uppercase(), style = Theme.type.label, color = Theme.colors.muted)
        content()
    }
}

@Composable
internal fun StatValue(text: String, color: Color = Theme.colors.text) =
    Text(text, style = Theme.type.h2, color = color, maxLines = 1)

@Composable
internal fun StatNote(text: String) =
    Text(text, style = Theme.type.body, color = Theme.colors.muted, maxLines = 1)

/** One line of a tab: the label dim on the left, the value bold on the right. */
@Composable
internal fun DetailRow(label: String, value: String, color: Color = Theme.colors.text, boldLabel: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.px), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, style = if (boldLabel) Theme.type.body.copy(fontWeight = FontWeight.SemiBold) else Theme.type.body,
            color = if (boldLabel) Theme.colors.text else Theme.colors.textDim, modifier = Modifier.weight(1f),
        )
        Text(value, style = Theme.type.body.copy(fontWeight = FontWeight.SemiBold), color = color)
    }
}

/** Why recordings, account details and the public IP are missing: the two passwords differ. */
@Composable
internal fun PasswordNote(retry: PasswordRetry) {
    Row(
        Modifier.fillMaxWidth().clip(Radii.card).background(Theme.colors.warning.copy(alpha = 0.18f)).padding(28.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.px),
    ) {
        Icon(Icons.Outlined.Info, null, Modifier.size(36.px), tint = Theme.colors.warning)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.px)) {
            Text(stringResource(CoreR.string.passwords_differ_title), style = Theme.type.h3, color = Theme.colors.text)
            Text(stringResource(CoreR.string.passwords_differ), style = Theme.type.body, color = Theme.colors.textDim)
        }
        WarningButton(stringResource(CoreR.string.passwords_try_again), retry::start, icon = Icons.Outlined.Refresh, loading = retry.trying)
    }
}
