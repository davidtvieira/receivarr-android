package tv.receivarr.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.Chip
import tv.receivarr.app.core.ui.SecondaryButton
import tv.receivarr.app.ui.theme.ReceivarrTheme

/** The shared buttons under the remote: OK presses, and the arrows skip a disabled one. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class ButtonsTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun `buttons in a sideways list keep their text`() {
        rule.setContent {
            ReceivarrTheme(Look()) {
                LazyRow {
                    item { Chip("Everything", true, {}) }
                    item { ActionButton("Everywhere", {}, Icons.Filled.PlayArrow) }
                }
            }
        }
        for (name in listOf("Everything", "Everywhere")) {
            val shown = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(name, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(shown) }
            assertTrue(shown.single().run { size.width > 0 && !hasVisualOverflow && lineCount == 1 })
        }
    }

    @Test
    fun `the remote presses buttons and skips disabled ones`() {
        val first = FocusRequester()
        val pressed = mutableListOf<String>()
        rule.setContent {
            ReceivarrTheme(Look()) {
                Column {
                    ActionButton("Watch", { pressed += "watch" }, Icons.Filled.PlayArrow, Modifier.focusRequester(first))
                    SecondaryButton("Off", { pressed += "off" }, Icons.Filled.PlayArrow, enabled = false)
                    Chip("All", false, { pressed += "all" })
                }
            }
        }
        rule.runOnIdle { first.requestFocus() }
        rule.onNodeWithText("Watch").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter); pressKey(Key.DirectionDown) }
        rule.onNodeWithText("All").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.runOnIdle { assertEquals(listOf("watch", "all"), pressed) }
    }
}
