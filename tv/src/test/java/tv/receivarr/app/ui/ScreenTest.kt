package tv.receivarr.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import tv.receivarr.app.core.model.Programme
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import org.junit.Assert.assertFalse
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.support.AppTest
import tv.receivarr.app.ui.account.AccountScreen
import tv.receivarr.app.ui.details.ProgrammeDialog
import tv.receivarr.app.ui.dialogs.AboutDialog
import tv.receivarr.app.ui.explore.ExploreScreen
import tv.receivarr.app.ui.guide.GuideScreen
import tv.receivarr.app.ui.home.HomeScreen
import tv.receivarr.app.ui.recordings.RecordingsScreen
import tv.receivarr.app.ui.search.SearchScreen
import tv.receivarr.app.ui.settings.SettingsScreen
import tv.receivarr.app.ui.theme.ReceivarrTheme
import tv.receivarr.core.R as CoreR
import java.time.Duration

/** Every screen draws with real data, and the main path from a new install to Home works. */
class ScreenTest : AppTest() {
    @get:Rule val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) {
        // Some screens animate for ever (loaders, the live preview): the clock is moved by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent { ReceivarrTheme(Look()) { content() } }
    }

    private fun see(text: String) = waitFor("\"$text\" on screen") {
        compose.mainClock.advanceTimeBy(200)
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    /** TV buttons answer the remote and the click action, not touch. [last]: a dialog's button, over the page's. */
    private fun click(text: String, last: Boolean = false) {
        see(text)
        val nodes = compose.onAllNodes(hasText(text) and hasClickAction())
        nodes[if (last) nodes.fetchSemanticsNodes().lastIndex else 0].performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(500)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
    }

    private fun count(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().size

    @Composable private fun entry() = remember { FocusRequester() }

    @Test fun `Home shows what is on`() {
        signIn()
        show { HomeScreen({ _, _ -> }, {}, entry()) }
        see("Live Derby")
        see("Evening News")
    }

    /** Focuses Home's first card and stays there longer than the preview waits. */
    private fun restOnFirstCard() {
        signIn()
        val entry = FocusRequester()
        show { HomeScreen({ _, _ -> }, {}, entry) }
        see("Live Derby")
        compose.runOnIdle { entry.requestFocus() }
        repeat(20) { compose.mainClock.advanceTimeBy(200); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
    }

    @Test fun `a card focused on Home plays in the big card`() {
        restOnFirstCard()
        waitFor { app.playback.state.value.preview }
    }

    @Test fun `with Live preview off, nothing plays on Home`() {
        await { app.settings.saveLivePreview(false) }
        restOnFirstCard()
        assertEquals(null, app.playback.state.value.channel)
    }

    @Test fun `the Guide lists channels and their programmes`() {
        signIn()
        show { GuideScreen({ _, _ -> }, {}, entry()) }
        see("Live Derby")
        see("3 channels")
    }

    @Test fun `Explore has its category rows`() {
        signIn()
        show { ExploreScreen({ _, _ -> }, {}, entry()) }
        see("Football")
        see("News")
    }

    @Test fun `Search asks for a query`() {
        signIn()
        show { SearchScreen({ _, _ -> }, {}, entry()) }
        see("Search")
    }

    @Test fun `Recordings lists what is scheduled`() {
        val start = System.currentTimeMillis() + 3_600_000
        server.companionRecordings = """[{"id":1,"channelId":"1","title":"Cup Final","start":$start,"end":${start + 1},"status":"scheduled","mine":true}]"""
        signIn()
        waitFor { app.session.session.value != null }
        show { RecordingsScreen({ _, _ -> }, {}, entry()) }
        await { app.recordings.refresh() }
        see("Cup Final")
        click("Cancel recording")
        see("This scheduled recording will not happen")
    }

    @Test fun `Settings has its sections and clears the history after asking`() {
        signIn()
        app.user.recordChannelOpened("1", null)
        waitFor { app.user.data.value.recents.isNotEmpty() }
        show { SettingsScreen(entry(), onAbout = {}) }
        see("Watch history")
        click("Clear history")
        waitFor("the question") { compose.mainClock.advanceTimeBy(200); count("Clear history") == 2 }
        click("Clear history", last = true)
        waitFor { app.user.data.value.recents.isEmpty() }
    }

    @Test fun `a switch in Settings waits for Save, and Discard takes it back`() {
        signIn()
        show { SettingsScreen(entry(), onAbout = {}) }
        fun flip() = compose.onAllNodes(isToggleable())[0].performSemanticsAction(SemanticsActions.OnClick)
        flip()
        waitFor("the bar") { compose.mainClock.advanceTimeBy(200); count("Discard") == 1 }
        compose.onAllNodes(isToggleable())[0].assertIsOff()
        click("Discard")
        waitFor("no bar") { compose.mainClock.advanceTimeBy(200); count("Discard") == 0 }
        compose.onAllNodes(isToggleable())[0].assertIsOn()
        flip()
        waitFor("the bar") { compose.mainClock.advanceTimeBy(200); count("Save") == 1 }
        click("Save")
        waitFor("the toast") { compose.mainClock.advanceTimeBy(200); app.toasts.current.value?.text?.id == CoreR.string.settings_saved }
        compose.onAllNodes(isToggleable())[0].assertIsOff()
    }

    @Test fun `Refresh now says whether the guide came`() {
        signIn()
        show { SettingsScreen(entry(), onAbout = {}) }
        fun said() = app.toasts.current.value?.text?.id
        click("Refresh now")
        waitFor("the toast") { compose.mainClock.advanceTimeBy(200); said() == CoreR.string.settings_guide_updated }
        server.failOnce["/xmltv.php"] = 500
        click("Refresh now")
        waitFor("the error") { compose.mainClock.advanceTimeBy(200); said() == CoreR.string.toast_reason }
    }

    @Test fun `Account shows who is signed in and when it runs out`() {
        signIn()
        waitFor { app.session.session.value != null }
        show { AccountScreen(entry()) }
        see("Ana Silva")
        see("2027")
    }

    @Test fun `a programme opens with its description and Watch`() {
        signIn()
        val airing = Airing(channel("1"), app.tv.data.value.programmes(channel("1"))[1])
        var watched = false
        // No catch-up: Watch goes straight to live, with no choice to make.
        show { ProgrammeDialog(airing, catchup = false, onWatch = { watched = true }, onReplay = {}, onDismiss = {}) }
        see("Live Derby")
        see("About Live Derby")
        click("Watch")
        waitFor("Watch") { watched }
    }

    @Test fun `a programme that isn't on now can open its channel, unless that is already on`() {
        signIn()
        val now = System.currentTimeMillis()
        fun at(start: Long) = Airing(channel("1"), Programme(now + start, now + start + 1_800_000, "Another Derby"))
        var shown by mutableStateOf(at(3_600_000))
        var onLive by mutableStateOf(false)
        var watched = 0
        show { ProgrammeDialog(shown, catchup = false, onWatch = { watched++ }, onReplay = {}, onDismiss = {}, onLive = onLive) }
        click("Watch channel")
        waitFor("the channel") { watched == 1 }
        shown = at(-7_200_000) // over, with nothing to replay
        see("Catch-up is turned off")
        click("Watch channel")
        waitFor("the channel") { watched == 2 }
        onLive = true
        waitFor("no button") { compose.mainClock.advanceTimeBy(200); compose.onAllNodesWithText("Watch channel").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun `About names the versions`() {
        signIn()
        show { AboutDialog(onDismiss = {}) }
        see("0.35")
    }

    @Test fun `different passwords are warned about on signing in, and on the account page`() {
        server.ownPassword = "another"
        signIn(companion = false)
        waitFor { app.session.passwordWarning.value }
        show { PasswordWarning(); AccountScreen(entry()) }
        see("Some features are off")
        waitFor("both") { compose.onAllNodesWithText("Your Dispatcharr password", substring = true).fetchSemanticsNodes().size == 2 }
        click("OK", last = true)
        assertFalse(app.session.passwordWarning.value)
        see("Your Dispatcharr password")
        server.ownPassword = null
        click("Try again")
        see("Ana Silva")
        assertFalse(app.session.passwordsDiffer.value)
    }

    @Test fun `a new install goes from setup to sign-in to Home`() {
        show { AppRoot() }
        app.session.start()
        see("Set up Receivarr")
        see("does not provide any channels")
        await { app.session.saveServers(tv.receivarr.app.core.data.Servers(server.url, server.url)) }
        see("Sign in")
        await { app.session.signIn(login) }
        see("Live Derby")
    }
}
