package tv.receivarr.app.ui.components

import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.TvScale
import tv.receivarr.app.ui.theme.px

/** One entry of an [ActionMenu]. */
data class MenuAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** A small menu of actions beside its anchor (e.g. a card's long-press options). */
@Composable
fun ActionMenu(actions: List<MenuAction>, onDismiss: () -> Unit) {
    val first = rememberFocusWhenShown()
    // Opened by a long press: OK may still be held. Its repeats and release are ignored; only
    // a fresh press inside the menu counts.
    var armed by remember { mutableStateOf(false) }
    Popup(popupPositionProvider = BesideAnchor, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        TvScale {
            Column(
                Modifier
                    .onPreviewKeyEvent { e ->
                        when {
                            // Still held from the long press: its repeats and release are ignored.
                            e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0 && !armed -> true
                            e.type == KeyEventType.KeyDown -> { armed = true; false }
                            e.type == KeyEventType.KeyUp -> !armed
                            else -> false
                        }
                    }.width(IntrinsicSize.Max).widthIn(min = 260.px).shadow(16.px, Radii.card).clip(Radii.card).background(Theme.colors.surface).padding(8.px),
                verticalArrangement = Arrangement.spacedBy(4.px),
            ) {
                actions.forEachIndexed { i, (label, icon, action) ->
                    FocusRow(
                        onClick = { onDismiss(); action() },
                        modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 18.px, vertical = 12.px),
                            horizontalArrangement = Arrangement.spacedBy(14.px),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(icon, null, Modifier.size(24.px))
                            Text(label, style = Theme.type.body)
                        }
                    }
                }
            }
        }
    }
}

/** Places a popup just right of its anchor (left if there's no room), top-aligned with it. */
private object BesideAnchor : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val gap = anchorBounds.width / 12
        val right = anchorBounds.right + gap
        val x = if (right + popupContentSize.width <= windowSize.width) right else anchorBounds.left - gap - popupContentSize.width
        val y = anchorBounds.top.coerceAtMost(windowSize.height - popupContentSize.height)
        return IntOffset(x, y)
    }
}

/** A channel's long-press menu: watch it, or add it to / remove it from the favourites. */
@Composable
fun ChannelMenu(favourite: Boolean, onWatch: () -> Unit, onToggleFavourite: () -> Unit, onDismiss: () -> Unit) = ActionMenu(
    listOf(
        MenuAction(stringResource(CoreR.string.watch), Icons.Filled.PlayArrow, onWatch),
        MenuAction(
            stringResource(if (favourite) CoreR.string.fav_remove else CoreR.string.fav_add),
            if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline,
            onToggleFavourite,
        ),
    ),
    onDismiss,
)

/** A programme card's long-press menu: watch it (when it's on now), or see more about it. */
@Composable
fun ProgrammeMenu(live: Boolean, onWatch: () -> Unit, onInfo: () -> Unit, onDismiss: () -> Unit) = ActionMenu(
    listOfNotNull(
        MenuAction(stringResource(CoreR.string.watch), Icons.Filled.PlayArrow, onWatch).takeIf { live },
        MenuAction(stringResource(CoreR.string.more_info), Icons.Outlined.Info, onInfo),
    ),
    onDismiss,
)
