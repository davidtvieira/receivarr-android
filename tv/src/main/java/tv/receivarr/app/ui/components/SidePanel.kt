package tv.receivarr.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.TvDialog
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/** Closes the enclosing [SidePanel] with its slide-out; null outside one. */
val LocalPanelClose = compositionLocalOf<(() -> Unit)?> { null }

/**
 * The app's dialogs: an off-canvas panel, full height, sliding in from the right over a
 * dimmed screen and back out to the right on Back or [LocalPanelClose]; [onDismiss] runs
 * once it is gone. Its own window, so focus stays inside and returns to the opener.
 * [scroll] off lets the content lay itself out (e.g. actions pinned to the bottom).
 */
@Composable
fun SidePanel(
    onDismiss: () -> Unit,
    width: Int = 900,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val close = { shown.targetState = false }
    LaunchedEffect(shown.isIdle, shown.currentState) {
        if (shown.isIdle && !shown.currentState && !shown.targetState) onDismiss()
    }
    TvDialog(close) {
        CompositionLocalProvider(LocalPanelClose provides close) {
            Box(Modifier.fillMaxSize()) {
                AnimatedVisibility(shown, enter = fadeIn(motion()), exit = fadeOut(motion())) {
                    Box(Modifier.fillMaxSize().background(Color(0x990A0B0D)))
                }
                AnimatedVisibility(
                    shown, Modifier.align(Alignment.CenterEnd),
                    enter = slideInHorizontally(motion()) { it },
                    exit = slideOutHorizontally(motion()) { it },
                ) {
                    Column(
                        Modifier
                            .width(width.px)
                            .fillMaxHeight()
                            .background(Theme.colors.surface)
                            .firstFocus()
                            .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                        content = content,
                    )
                }
            }
        }
    }
}

/**
 * The app-wide rule for panels and modals: once shown, something inside has the focus. A panel
 * that picks its own (the chosen option, a field) keeps it; otherwise its first option gets it.
 */
@Composable
fun Modifier.firstFocus(): Modifier {
    val fallback = remember { FocusRequester() }
    var inside by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(350) // after the window and the panel's own request
        if (!inside) runCatching { fallback.requestFocus() }
    }
    return this.onFocusChanged { inside = it.hasFocus }.focusRequester(fallback).focusGroup()
}

/** First focus inside a new window: waits for the window to take focus, then requests it. */
suspend fun FocusRequester.requestWhenShown() {
    delay(120)
    runCatching { requestFocus() }
}

/** A [FocusRequester] that takes the focus as soon as its item is on screen (again when [key] changes). */
@Composable
fun rememberFocusWhenShown(key: Any? = Unit): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(key) { requester.requestWhenShown() }
    return requester
}
