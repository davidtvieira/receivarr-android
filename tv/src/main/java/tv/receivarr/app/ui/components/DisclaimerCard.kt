package tv.receivarr.app.ui.components

import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import tv.receivarr.app.R
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** No content provided, own use, own responsibility: on a tinted card so it stands apart. */
@Composable
fun DisclaimerCard(modifier: Modifier = Modifier) {
    val c = Theme.colors
    Box(
        modifier
            .fillMaxWidth()
            .background(c.warning.copy(alpha = 0.12f), RoundedCornerShape(16.px))
            .padding(horizontal = 24.px, vertical = 16.px),
    ) {
        Text(stringResource(CoreR.string.disclaimer), style = Theme.type.body, color = c.textDim)
    }
}
