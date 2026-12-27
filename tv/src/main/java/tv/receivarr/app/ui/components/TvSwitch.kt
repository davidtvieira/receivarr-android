package tv.receivarr.app.ui.components

import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/** An on/off switch for the remote: OK flips it; focus shows a near-white ring. */
@Composable
fun TvSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Theme.colors
    val knob by animateDpAsState(if (checked) 32.px else 0.px, motion(), label = "knob")
    Surface(
        onClick = { onChange(!checked) },
        // Off for good: faded, and the arrows skip it.
        modifier = modifier.size(width = 76.px, height = 44.px).alpha(if (enabled) 1f else 0.4f).focusProperties { canFocus = enabled }
            .semantics { role = Role.Switch; toggleableState = ToggleableState(checked) },
        enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(Radii.pill),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (checked) c.accent else c.tint,
            focusedContainerColor = if (checked) c.accent else c.surfaceFocus,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.px, FOCUS_FILL), shape = Radii.pill),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Box(Modifier.padding(6.px), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.offset(x = knob).size(32.px).clip(CircleShape).background(if (checked) c.onAccent else c.textDim))
        }
    }
}
