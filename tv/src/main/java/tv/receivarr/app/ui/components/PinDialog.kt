package tv.receivarr.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.dialogs.CenterModal
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/** A 4-digit PIN is all there is. */
const val PIN_LENGTH = 4

/**
 * Asks for a PIN: four dots, a number pad, and the remote's number keys. When four digits are
 * in, [onPin] checks them: null accepts, otherwise its text shows and the dots clear.
 */
@Composable
fun PinDialog(title: String, subtitle: String?, onPin: (String) -> String?, onDismiss: () -> Unit) {
    val c = Theme.colors
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val first = rememberFocusWhenShown()

    fun type(d: Int) {
        if (pin.length >= PIN_LENGTH) return
        pin += d
        error = null
        if (pin.length == PIN_LENGTH) {
            error = onPin(pin)
            pin = ""
        }
    }

    CenterModal(onDismiss, width = 640) {
        Column(
            Modifier.onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val d = e.key.digit()
                when {
                    d != null -> { type(d); true }
                    e.key == Key.Backspace || e.key == Key.Delete -> { pin = pin.dropLast(1); true }
                    else -> false
                }
            },
            verticalArrangement = Arrangement.spacedBy(28.px, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header: a lock in an accent circle, the title and what it's for.
            Box(Modifier.size(88.px).clip(CircleShape).background(c.accentSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(44.px), tint = c.accent)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.px)) {
                Text(title, style = Theme.type.h2, color = c.text)
                subtitle?.let { Text(it, style = Theme.type.body, color = c.textDim) }
            }
            // The digits typed so far: filled dots in the accent, empty ones ringed.
            Row(horizontalArrangement = Arrangement.spacedBy(28.px)) {
                repeat(PIN_LENGTH) { i ->
                    val filled = i < pin.length
                    val fill by animateColorAsState(if (filled) c.accent else Color.Transparent, motion(), label = "dot")
                    Box(
                        Modifier.size(28.px).clip(CircleShape).background(fill)
                            .border(3.px, if (filled) c.accent else c.text.copy(alpha = 0.3f), CircleShape),
                    )
                }
            }
            Text(error ?: " ", style = Theme.type.body, color = c.danger)
            // Number pad: round keys, 1–9, then 0 and erase.
            Column(verticalArrangement = Arrangement.spacedBy(KEY_GAP.px), horizontalAlignment = Alignment.CenterHorizontally) {
                for (row in listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP.px)) {
                        row.forEach { d -> PadKey({ type(d) }, if (d == 1) Modifier.focusRequester(first) else Modifier) { Text("$d", style = Theme.type.h2) } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP.px)) {
                    Spacer(Modifier.size(KEY.px))
                    PadKey({ type(0) }) { Text("0", style = Theme.type.h2) }
                    PadKey({ pin = pin.dropLast(1) }, quiet = true) {
                        Icon(Icons.AutoMirrored.Outlined.Backspace, null, Modifier.size(36.px))
                    }
                }
            }
        }
    }
}

private const val KEY = 104
private const val KEY_GAP = 20

/** One round key of the pad, its content centred; [quiet] ones have no fill until focused. */
@Composable
private fun PadKey(onClick: () -> Unit, modifier: Modifier = Modifier, quiet: Boolean = false, content: @Composable () -> Unit) {
    val c = Theme.colors
    var focused by remember { mutableStateOf(false) }
    val rest = if (quiet) Color.Transparent else c.text.copy(alpha = 0.08f)
    val fill by animateColorAsState(if (focused) FOCUS_FILL else rest, motion(), label = "key")
    val ink by animateColorAsState(if (focused) FOCUS_CONTENT else c.text, motion(), label = "keyInk")
    Surface(
        onClick = onClick,
        modifier = modifier.size(KEY.px).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = fill, focusedContainerColor = fill, contentColor = ink, focusedContentColor = ink,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

/** The digit a number key types, if it is one. */
fun Key.digit(): Int? = when (this) {
    Key.Zero, Key.NumPad0 -> 0
    Key.One, Key.NumPad1 -> 1
    Key.Two, Key.NumPad2 -> 2
    Key.Three, Key.NumPad3 -> 3
    Key.Four, Key.NumPad4 -> 4
    Key.Five, Key.NumPad5 -> 5
    Key.Six, Key.NumPad6 -> 6
    Key.Seven, Key.NumPad7 -> 7
    Key.Eight, Key.NumPad8 -> 8
    Key.Nine, Key.NumPad9 -> 9
    else -> null
}
