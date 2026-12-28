package tv.receivarr.app.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performImeAction
import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.support.FocusTest
import tv.receivarr.app.ui.start.SetupScreen

/** First run with a remote: the keyboard opens when asked, and "Next" types on in the next field. */
@OptIn(ExperimentalTestApi::class)
class SetupFocusTest : FocusTest() {

    private fun typing() = compose.onAllNodes(hasSetTextAction() and isFocused()).fetchSemanticsNodes()

    private fun setup() {
        // The screen takes what it needs from the application, as in the app.
        show { SetupScreen() }
    }

    /** Past the first step (Tailscale), which starts on its Skip button. */
    private fun server() {
        setup()
        press(androidx.compose.ui.input.key.Key.DirectionCenter)
    }

    @Test fun `setup opens with the address selected and no keyboard`() {
        server()
        assertEquals(0, typing().size)
    }

    @Test fun `Next on the address types on in the username`() {
        server()
        // "Use as Dispatcharr", above the address.
        press(androidx.compose.ui.input.key.Key.DirectionUp)
        press(androidx.compose.ui.input.key.Key.DirectionUp)
        press(androidx.compose.ui.input.key.Key.DirectionCenter)
        press(androidx.compose.ui.input.key.Key.DirectionDown)
        press(androidx.compose.ui.input.key.Key.DirectionCenter)
        val first = typing().single().id
        compose.onAllNodes(hasSetTextAction() and isFocused())[0].performImeAction()
        settle()
        val second = typing().single().id
        assert(first != second) { "still typing in the same field" }
    }

    @Test fun `Tailscale is offered before there is a server`() {
        setup()
        assert(compose.onAllNodes(androidx.compose.ui.test.hasText("Tailscale VPN")).fetchSemanticsNodes().isNotEmpty())
        compose.onNode(androidx.compose.ui.test.isToggleable()).assertIsEnabled()
    }

    @Test fun `where Tailscale can't run its switch can't be used`() {
        org.robolectric.shadows.ShadowBuild.setSupportedAbis(arrayOf("x86_64", "arm64-v8a"))
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        context.applicationInfo.nativeLibraryDir = "/data/app/x/lib/arm64"
        tv.receivarr.app.core.tailnet.Tailnet.init(context)
        setup()
        assert(compose.onAllNodes(androidx.compose.ui.test.hasText("Not available in this version of the app")).fetchSemanticsNodes().isNotEmpty())
        compose.onNode(androidx.compose.ui.test.isToggleable()).assertIsNotEnabled()
        // And the remote goes on without it.
        press(androidx.compose.ui.input.key.Key.DirectionCenter)
        assert(compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty())
    }
}
