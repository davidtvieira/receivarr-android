package tv.receivarr.app.ui.components

import tv.receivarr.app.core.ui.resolve
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import tv.receivarr.app.core.data.Toasts
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/**
 * Toast in the Android TV manner: a card that slides in at the top right, over everything
 * (the player too). An icon in a tinted circle says what kind (done, warning, error); the
 * text beside it. Errors get a red edge.
 */
@Composable
fun ToastHost(toasts: Toasts, modifier: Modifier = Modifier) {
    val toast by toasts.current.collectAsState()
    LaunchedEffect(toast?.id) {
        val t = toast ?: return@LaunchedEffect
        delay(t.kind.durationMs)
        toasts.dismiss(t.id)
    }
    val c = Theme.colors
    AnimatedVisibility(
        toast != null, modifier,
        enter = fadeIn(motion()) + slideInHorizontally(motion()) { it / 3 },
        exit = fadeOut(motion()) + slideOutHorizontally(motion()) { it / 3 },
    ) {
        val t = toast ?: return@AnimatedVisibility
        val (accent, icon) = when (t.kind) {
            Toasts.Kind.INFO -> c.accent to Icons.Outlined.CheckCircle
            Toasts.Kind.WARNING -> c.warning to Icons.Outlined.WarningAmber
            Toasts.Kind.ERROR -> c.danger to Icons.Outlined.ErrorOutline
        }
        val text = t.text.resolve()
        val shape = RoundedCornerShape(24.px)
        Row(
            Modifier
                .widthIn(min = 420.px, max = 640.px)
                .shadow(24.px, shape)
                .clip(shape)
                // Dark and nearly opaque whatever the theme, as the TV's own notifications.
                .background(Color(0xF21F1F23))
                .then(if (t.kind == Toasts.Kind.ERROR) Modifier.border(BorderStroke(2.px, accent), shape) else Modifier)
                .padding(horizontal = 24.px, vertical = 20.px),
            horizontalArrangement = Arrangement.spacedBy(20.px),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(56.px).clip(CircleShape).background(accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(32.px))
            }
            Text(text, style = Theme.type.body, color = Color(0xFFFAFAFA), maxLines = 3)
        }
    }
}
