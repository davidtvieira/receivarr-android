package tv.receivarr.app.ui.start

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import tv.receivarr.app.ui.components.appBackground
import tv.receivarr.app.ui.components.firstFocus
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/** Centred card on the dark ground, shared by Setup, Sign-in and the version gate. */
@Composable
fun StartCard(
    width: Int,
    below: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().appBackground(), contentAlignment = Alignment.Center) {
        // Something is always focused: the screen's own pick, else its first control.
        Column(Modifier.firstFocus().verticalScroll(rememberScrollState()).padding(vertical = 27.px), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier
                    .width(width.px)
                    .background(Theme.colors.surface, Radii.dialog)
                    .border(1.px, Theme.colors.border, Radii.dialog)
                    .padding(44.px),
                verticalArrangement = Arrangement.spacedBy(14.px),
                content = content,
            )
            Box(Modifier.padding(top = 20.px)) { below() }
        }
    }
}
