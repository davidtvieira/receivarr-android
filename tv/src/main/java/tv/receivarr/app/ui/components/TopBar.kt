package tv.receivarr.app.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.tv.material3.Text
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** Page title row used by pages that have one. */
@Composable
fun TopBar(title: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 48.px, vertical = 27.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = Theme.type.h2, color = Theme.colors.text)
        Spacer(Modifier.weight(1f))
        actions()
        Clock(Modifier.padding(start = 24.px))
    }
}
