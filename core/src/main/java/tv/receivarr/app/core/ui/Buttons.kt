package tv.receivarr.app.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

// --- The buttons of the TV and phone apps -----------------------------------------------
// Both apps use these and no others (the checkButtons build check refuses the Material ones).
// Every button has an icon, but the player's "Back to live", as on the web. Pick by what it does:
//   ActionButton    any normal action, even several side by side (Watch and Record): the accent.
//   SecondaryButton a minor extra next to the actions (More info, Show more): a faint grey tint.
//   DangerButton    deletes or stops something (Delete, Stop / Cancel recording, Sign out, Clear): red.
//   WarningButton   puts right what a warning is about, inside that warning (Try again): yellow.
//   CancelButton    leaves without doing anything (Cancel, Back, Close): no fill, dimmer text, the quietest.
//   RoundButton     icon only, in rows (player controls, the guide's bar).
//   Chip            not an action but a filter, or a pick in a row.
// The look is the same everywhere; ButtonMetrics holds what the screen asks for: sizes, and on a
// TV the remote's focus (a solid fill and a slight lift).

/** What differs between a sofa and a hand. Each app's theme provides its own; the phone's are the default. */
@Immutable
data class ButtonMetrics(
    /** Used with a remote: focus fills the button, and there is no touch ripple. */
    val remote: Boolean = false,
    val text: TextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    val badge: TextStyle = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold),
    val height: Dp = 48.dp,
    val sidePadding: Dp = 18.dp,
    val topPadding: Dp = 8.dp,
    val gap: Dp = 8.dp,
    val icon: Dp = 20.dp,
    val round: Dp = 48.dp,
    val chipHeight: Dp = 40.dp,
    val chipPadding: Dp = 14.dp,
    val chipIcon: Dp = 18.dp,
    val dot: Dp = 12.dp,
)

val LocalButtonMetrics = staticCompositionLocalOf { ButtonMetrics() }

/** False in the TV's players: their round buttons stay just icons (the label is only read out). */
val LocalIconLabels = staticCompositionLocalOf { true }

enum class ButtonKind { ACTION, SECONDARY, DANGER, WARNING, CANCEL }

@Composable
fun ActionButton(text: String, onClick: () -> Unit, icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) =
    PillButton(text, onClick, icon, modifier, ButtonKind.ACTION, enabled, loading)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, icon: ImageVector?, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) =
    PillButton(text, onClick, icon, modifier, ButtonKind.SECONDARY, enabled, loading)

@Composable
fun DangerButton(text: String, onClick: () -> Unit, icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) =
    PillButton(text, onClick, icon, modifier, ButtonKind.DANGER, enabled, loading)

@Composable
fun WarningButton(text: String, onClick: () -> Unit, icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) =
    PillButton(text, onClick, icon, modifier, ButtonKind.WARNING, enabled, loading)

@Composable
fun CancelButton(text: String, onClick: () -> Unit, icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) =
    PillButton(text, onClick, icon, modifier, ButtonKind.CANCEL, enabled, loading)

/**
 * The look behind the five button types (use those; this only where the type is chosen at run time):
 * a soft tint of its colour at rest; focused with a remote, a solid fill and a slight lift. No outlines.
 * [loading]: what it started is still running. A spinner takes the icon's place and pressing again does
 * nothing, but it is not disabled, so a remote's focus stays on it.
 */
@Composable
fun PillButton(
    text: String, onClick: () -> Unit, icon: ImageVector?, modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.ACTION, enabled: Boolean = true, loading: Boolean = false,
) {
    val c = LocalColors.current
    val m = LocalButtonMetrics.current
    val soft = if (c.isDark) 0.16f else 0.12f
    val (fill, ink) = when (kind) {
        ButtonKind.ACTION -> c.accent.copy(alpha = soft) to c.accent
        ButtonKind.DANGER -> c.danger.copy(alpha = soft) to c.danger
        // Stronger than the others, as it sits on a warning's own yellow; yellow text can't be read on a light theme.
        ButtonKind.WARNING -> c.warning.copy(alpha = if (c.isDark) 0.24f else 0.40f) to if (c.isDark) c.warning else c.text
        ButtonKind.SECONDARY -> c.text.copy(alpha = 0.10f) to c.text
        ButtonKind.CANCEL -> Color.Transparent to c.textDim
    }
    val (focusFill, focusInk) = when (kind) {
        ButtonKind.ACTION -> c.accent to c.onAccent
        ButtonKind.DANGER -> c.danger to Color(0xFFFBFBFC)
        ButtonKind.WARNING -> c.warning to Color(0xFF18181B)
        else -> c.focus to c.onFocus
    }
    var focused by remember { mutableStateOf(false) }
    // The slight lift suits a pill; a wide bar would grow past its panel, so it stays put.
    var wide by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val content = (if (focused) focusInk else ink).let { if (enabled) it else it.copy(alpha = 0.5f) }
    Row(
        modifier.asWideAsContent().heightIn(min = m.height).onSizeChanged { wide = with(density) { it.width.toDp() } > 420.dp }
            .pressable({ if (!loading) onClick() }, enabled, if (focused) focusFill else if (enabled) fill else fill.copy(alpha = fill.alpha * 0.4f), if (wide) 1f else 1.05f) { focused = it }
            .padding(horizontal = m.sidePadding, vertical = m.topPadding),
        Arrangement.spacedBy(m.gap, if (m.remote) Alignment.Start else Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (loading) Spinner(content, m.icon) else if (icon != null) Glyph(icon, null, m.icon, content)
        BasicText(text, Modifier.weight(1f, fill = false), m.text.copy(color = content))
    }
}

/**
 * A round button: only its icon at rest. With a remote, focus fills it and its [label] slides out
 * beside the icon (and back in when focus moves on), so a row stays quiet but every one says what it does.
 */
@Composable
fun RoundButton(
    icon: ImageVector,
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = LocalButtonMetrics.current.round,
    tint: Color = LocalColors.current.text,
    /** Behind the icon at rest, e.g. to stand out over a picture. */
    background: Color = Color.Transparent,
    enabled: Boolean = true,
    /** Read out instead of [label] when there's none to show. */
    contentDescription: String? = label,
    /** Written inside the icon (a rewind step), which is then drawn larger; [mirrored] turns it round. */
    inside: String? = null,
    mirrored: Boolean = false,
    iconSize: Dp = size * (if (inside != null) 0.78f else 0.5f),
) {
    val c = LocalColors.current
    val m = LocalButtonMetrics.current
    var focused by remember { mutableStateOf(false) }
    // Colours, width and label all move on the app's one motion, so moving from one button to
    // the next reads as one gesture: the last one's label folds as the new one's unfolds.
    val fill by animateColorAsState(if (focused) c.focus else background, motion(), label = "fill")
    val ink by animateColorAsState(if (focused) c.onFocus else tint, motion(), label = "ink")
    Row(
        modifier.height(size).alpha(if (enabled) 1f else 0.4f).pressable(onClick, enabled, fill) { focused = it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(size), Alignment.Center) { StepGlyph(icon, contentDescription, iconSize, ink, inside, mirrored) }
        if (m.remote && label != null && LocalIconLabels.current) AnimatedVisibility(
            focused,
            enter = expandHorizontally(motion()) + fadeIn(motion()),
            exit = fadeOut(motion()) + shrinkHorizontally(motion()),
        ) {
            BasicText(label, Modifier.padding(end = size * 0.4f), m.text.copy(color = ink), maxLines = 1)
        }
    }
}

/** An icon with a few characters [inside] it (a rewind step in its arrow); [mirrored] turns only the icon round. */
@Composable
fun StepGlyph(icon: ImageVector, contentDescription: String?, size: Dp, tint: Color, inside: String?, mirrored: Boolean = false) {
    Box(contentAlignment = Alignment.Center) {
        Glyph(icon, contentDescription, size, tint, Modifier.scale(if (mirrored) -1f else 1f, 1f))
        // The arrow's circle sits a little below the icon's middle.
        if (inside != null) BasicText(inside, Modifier.padding(top = size * 0.08f), LocalButtonMetrics.current.badge.copy(color = tint), maxLines = 1)
    }
}

/** Toggle pill (group pickers, filters, segmented switches): the accent when [selected]. */
@Composable
fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    icon: ImageVector? = null,
    /** An icon after the text, e.g. a dropdown's chevron. */
    trailing: ImageVector? = null,
    /** A colour dot before the text (e.g. the colour an option stands for). */
    dot: Color? = null,
    /** Off: shown faded and can't be focused or pressed. */
    enabled: Boolean = true,
    /** Being moved (reordering): the ActionButton's focused look, a little larger. */
    moving: Boolean = false,
) {
    val c = LocalColors.current
    val m = LocalButtonMetrics.current
    var focused by remember { mutableStateOf(false) }
    val (fill, ink) = when {
        focused && moving -> c.accent to c.onAccent
        focused -> c.focus to c.onFocus
        selected -> c.accent to c.onAccent
        else -> c.text.copy(alpha = 0.08f) to c.text
    }
    Row(
        modifier.asWideAsContent().heightIn(min = m.chipHeight).alpha(if (enabled) 1f else 0.4f).semantics { this.selected = selected }
            .pressable(onClick, enabled, fill, if (moving) 1.12f else 1.08f) { focused = it }
            .padding(horizontal = if (text.isEmpty()) m.chipPadding * 0.64f else m.chipPadding, vertical = m.gap / 2),
        Arrangement.spacedBy(m.gap), Alignment.CenterVertically,
    ) {
        if (dot != null) ColorDot(dot)
        if (icon != null) Glyph(icon, text.ifEmpty { null }, m.chipIcon, ink)
        if (text.isNotEmpty()) BasicText(text, Modifier.weight(1f, fill = false), m.text.copy(color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) {
            BasicText(
                "$count", Modifier.clip(PILL).background(c.bg.copy(alpha = 0.25f)).padding(horizontal = m.gap, vertical = 1.dp),
                m.badge.copy(color = ink),
            )
        }
        if (trailing != null) Glyph(trailing, null, m.chipIcon, ink)
    }
}

/** A small round swatch, ringed so a near-white or near-black one shows on any background. */
@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(LocalButtonMetrics.current.dot).clip(CircleShape).background(color)
            .border(1.dp, LocalColors.current.text.copy(alpha = 0.25f), CircleShape),
    )
}

private val PILL = RoundedCornerShape(percent = 50)

@Composable
private fun Glyph(icon: ImageVector, contentDescription: String?, size: Dp, tint: Color, modifier: Modifier = Modifier) =
    Image(icon, contentDescription, modifier.size(size), colorFilter = ColorFilter.tint(tint))

/**
 * In a row that scrolls sideways the width is unlimited, and a text that takes "what is left" would get none:
 * there, the button is told its own natural width.
 */
private fun Modifier.asWideAsContent() = layout { content, limits ->
    val placed = content.measure(
        if (limits.hasBoundedWidth) limits else limits.copy(maxWidth = maxOf(limits.minWidth, content.maxIntrinsicWidth(limits.maxHeight))),
    )
    layout(placed.width, placed.height) { placed.place(0, 0) }
}

/**
 * Pressed by a finger, or by the remote's OK, with [fill] behind it. On a TV it grows to [lift] while focused, is
 * skipped by the arrows when disabled, and can take focus whatever the box believes about touch mode.
 */
@Composable
private fun Modifier.pressable(onClick: () -> Unit, enabled: Boolean, fill: Color, lift: Float = 1f, onFocus: (Boolean) -> Unit): Modifier {
    val remote = LocalButtonMetrics.current.remote
    val source = remember { MutableInteractionSource() }
    if (!remote) return clip(PILL).background(fill).clickable(source, LocalIndication.current, enabled, role = Role.Button, onClick = onClick)
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) lift else 1f, motion(), label = "lift")
    return zIndex(if (focused) 0.5f else 0f).scale(scale).clip(PILL).background(fill)
        .onFocusChanged { focused = it.isFocused; onFocus(it.isFocused) }
        .focusProperties { canFocus = enabled }
        .clickable(source, null, enabled, role = Role.Button, onClick = onClick)
}
