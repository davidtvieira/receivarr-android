package tv.receivarr.app.support

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import org.junit.Rule
import org.robolectric.Shadows.shadowOf
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.ui.theme.ReceivarrTheme
import java.time.Duration

/** Drives the app as a remote does, and says what has the focus. */
@OptIn(ExperimentalTestApi::class)
abstract class FocusTest : AppTest() {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    protected fun show(content: @Composable () -> Unit) {
        // Loaders and previews animate for ever: the clock is moved by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent { ReceivarrTheme(Look()) { content() } }
        settle()
    }

    /** Lets animations, scrolling and delayed focus requests finish. */
    protected fun settle() = repeat(10) {
        Thread.sleep(3) // some screens prepare their rows on a background thread
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        compose.mainClock.advanceTimeBy(150)
    }

    protected fun press(key: Key, times: Int = 1) = repeat(times) {
        compose.onAllNodes(isRoot()).onLast().performKeyInput { pressKey(key) }
        settle()
    }

    protected fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun words(n: SemanticsNode): List<String> =
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            n.children.flatMap(::words)

    private fun focusedNode(): SemanticsNode? = compose.onAllNodes(isFocused()).fetchSemanticsNodes().lastOrNull()

    /** The text of what has the focus; "" for an icon alone, null for nothing. */
    protected fun focused(): String? = focusedNode()?.let { words(it).joinToString(" · ") }

    /** Which item has the focus: the same number for as long as it stays on screen. */
    protected fun focusedId(): Int? = focusedNode()?.id

    /** The app as it opens, signed in, once the start loader has finished. */
    protected fun open(content: @Composable () -> Unit) {
        signIn()
        show(content)
        repeat(3) { settle() }
    }

    /** Where the focused item is, as "left,top". */
    protected fun focusedAt(): String? = focusedNode()?.boundsInRoot?.let { "${it.left.toInt()},${it.top.toInt()}" }
}
