package tv.receivarr.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.support.AppTest
import tv.receivarr.app.ui.theme.ReceivarrTheme

class ButtonLoadingTest : AppTest() {
    @get:Rule val compose = createComposeRule()

    @Test fun `a loading button keeps its size and the focus, and a second press does nothing`() {
        compose.mainClock.autoAdvance = false // the spinner never rests
        val focus = FocusRequester()
        var loading by mutableStateOf(false)
        var presses by mutableIntStateOf(0)
        compose.setContent {
            ReceivarrTheme(Look()) {
                ActionButton("Test", { presses++; loading = true }, Icons.Filled.Add, Modifier.testTag("b").focusRequester(focus), loading = loading)
            }
        }
        fun settle() = repeat(30) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
        compose.runOnIdle { focus.requestFocus() }
        settle()
        val before = compose.onNodeWithTag("b").getUnclippedBoundsInRoot()
        repeat(2) { compose.onNodeWithTag("b").performSemanticsAction(SemanticsActions.OnClick); settle() }
        assertEquals(1, presses)
        compose.onNodeWithTag("b").assertIsFocused()
        assertEquals(before, compose.onNodeWithTag("b").getUnclippedBoundsInRoot())
    }
}
