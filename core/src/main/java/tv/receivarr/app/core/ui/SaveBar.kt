package tv.receivarr.app.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import tv.receivarr.core.R

/**
 * Under the settings while something picked isn't saved: says so, with Discard and Save. The same bar as on the web.
 * [around]: the space around it; [save]: on the Save button, e.g. for the remote's focus.
 */
@Composable
fun SaveBar(shown: Boolean, onDiscard: () -> Unit, onSave: () -> Unit, modifier: Modifier = Modifier, around: PaddingValues = PaddingValues(), save: Modifier = Modifier) {
    val c = LocalColors.current
    val m = LocalButtonMetrics.current
    val shape = RoundedCornerShape(percent = 50)
    AnimatedVisibility(shown, modifier, enter = fadeIn(motion()) + expandVertically(motion()), exit = fadeOut(motion()) + shrinkVertically(motion())) {
        Row(
            Modifier.padding(around).fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.border, shape)
                .padding(start = m.sidePadding, top = m.gap, end = m.gap, bottom = m.gap),
            Arrangement.spacedBy(m.gap), Alignment.CenterVertically,
        ) {
            BasicText(stringResource(R.string.unsaved_changes), Modifier.weight(1f), m.text.copy(color = c.text))
            CancelButton(stringResource(R.string.discard), onDiscard, Icons.Outlined.Close)
            ActionButton(stringResource(R.string.settings_save), onSave, Icons.Outlined.Check, save)
        }
    }
}
