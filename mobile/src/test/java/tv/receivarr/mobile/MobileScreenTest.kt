package tv.receivarr.mobile

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import tv.receivarr.app.core.data.sayConnection
import tv.receivarr.app.core.data.testConnection
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Rule
import org.junit.Test
import tv.receivarr.app.core.data.Servers
import tv.receivarr.app.support.AppTest
import tv.receivarr.mobile.ui.MobileRoot

/** A phone, from a new install to watching. */
class MobileScreenTest : AppTest() {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun show() {
        // Loaders animate for ever: the clock is moved by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent { MobileRoot(app) }
    }

    private fun see(text: String) = waitFor("\"$text\" on screen") {
        compose.mainClock.advanceTimeBy(200)
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tap(text: String) {
        see(text)
        compose.onAllNodes(hasText(text, substring = true) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(500)
    }

    private fun labelled(label: String) = compose.onAllNodesWithContentDescription(label)

    @Test fun `the connection test says which servers answer`() {
        signIn()
        val context: android.content.Context = androidx.test.core.app.ApplicationProvider.getApplicationContext()
        fun ask(url: String) = kotlinx.coroutines.runBlocking { testConnection(context, app, Servers(url, null)) }
        assert(ask(server.url) == "Dispatcharr: OK" to true)
        assert(ask("http://127.0.0.1:1") == "Dispatcharr: not reachable" to false)
    }

    @Test fun `a server out of reach without Tailscale signed in says to sign in`() {
        signIn()
        val context: android.content.Context = androidx.test.core.app.ApplicationProvider.getApplicationContext()
        val tailscale = kotlinx.coroutines.flow.MutableStateFlow(tv.receivarr.app.core.tailnet.TailnetState(true, "NeedsLogin"))
        fun ask(url: String) = kotlinx.coroutines.runBlocking { sayConnection(context, app, Servers(url, null), tailscale) }
        assert(ask("http://nowhere.lan:1") == context.getString(tv.receivarr.core.R.string.tailscale_needs_login))
        // What the servers themselves would say after it is left out.
        val said = app.toasts.current.value
        app.toasts.error(tv.receivarr.app.core.data.Toasts.Message.DispatcharrUnreachable)
        assert(app.toasts.current.value == said)
        // Answering without Tailscale (at home, before the first sign-in) is simply fine.
        assert(ask(server.url) == "Dispatcharr: OK")
    }

    @Test fun `setup connects and signs in to Dispatcharr in one step`() {
        show()
        app.session.start()
        see("Step 1 of 2")
        val vm = tv.receivarr.app.core.screen.SetupViewModel(app.settings, app.session, app.toasts)
        vm.setSimple(false)
        vm.setAddress(server.url)
        vm.setUsername(login.username)
        vm.setPassword(login.password)
        vm.connect()
        see("Sport TV 1")
    }

    @Test fun `setup, sign-in, then the channels`() {
        show()
        app.session.start()
        see("Set up Receivarr")
        await { app.session.saveServers(Servers(server.url, server.url)) }
        see("Sign in")
        await { app.session.signIn(login) }
        see("Sport TV 1")
        see("Live Derby")
    }

    @Test fun `a channel starred in search is a favourite, and its programme plays from the guide`() {
        signIn()
        show()
        see("Sport TV 1")
        tab("Search")
        compose.onNode(hasSetTextAction()).performTextInput("sport tv 1")
        see("CHANNELS")
        labelled("Add to favourites")[0].performSemanticsAction(SemanticsActions.OnClick)
        waitFor { app.user.data.value.profile.favs == listOf("1") }
        tab("TV Guide")
        tap("Live Derby")
        tap("Watch")
        waitFor { app.playback.state.value.channel?.id == "1" }
        // Only the loading, with no menu over it, until a tap.
        compose.mainClock.advanceTimeBy(1_000)
        assert(labelled("Pause").fetchSemanticsNodes().isEmpty() && labelled("Back").fetchSemanticsNodes().isEmpty())
        compose.onAllNodes(isRoot())[0].performTouchInput { click(center) }
        waitFor("the player") { compose.mainClock.advanceTimeBy(200); labelled("Back").fetchSemanticsNodes().isNotEmpty() }
        labelled("Back")[0].performSemanticsAction(SemanticsActions.OnClick)
        waitFor { app.playback.state.value.channel == null }
        // Back on the page it was opened from.
        waitFor("the guide again") { compose.mainClock.advanceTimeBy(200); compose.onAllNodes(hasText("TV Guide") and isSelected()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun more(name: String) {
        tab("More")
        tap(name)
    }

    private fun tab(name: String) {
        see(name)
        compose.onAllNodes(hasText(name) and hasClickAction() and isSelectable())[0].performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(500)
    }

    @Test fun `the app opens on Home, and the bottom menu opens the guide`() {
        signIn()
        show()
        see("On now")
        see("Live Derby")
        tab("TV Guide")
        tap("Live Derby")
        see("Watch")
    }

    @Test fun `search finds a programme, and account signs out`() {
        signIn()
        show()
        see("Sport TV 1")
        tab("Search")
        compose.onNode(hasSetTextAction()).performTextInput("derby")
        see("ON NOW")
        see("Live Derby")
        tab("Home")
        more("Account")
        tap("Sign out")
        see("Sign out?")
        compose.onAllNodes(hasText("Sign out") and hasClickAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performSemanticsAction(SemanticsActions.OnClick)
        see("Sign in")
    }

    @Test fun `Refresh now says whether the guide came`() {
        signIn()
        show()
        more("Settings")
        tap("Refresh now")
        see("Guide updated")
        app.toasts.current.value?.let { app.toasts.dismiss(it.id) }
        server.failOnce["/xmltv.php"] = 500
        tap("Refresh now")
        see("Couldn't update the guide · Server error")
    }

    @Test fun `Refresh now asks the companion too`() {
        signIn(companion = true)
        show()
        more("Settings")
        tap("Refresh now")
        waitFor { server.asked("POST", "/refresh").size == 1 }
        // How often is set in Dispatcharr.
        compose.onAllNodesWithText("Refresh channels and guide").assertCountEquals(0)
    }

    @Test fun `different passwords are warned about on signing in, and on the account page`() {
        server.ownPassword = "another"
        signIn(companion = false)
        show()
        see("Some features are off")
        tap("OK")
        waitFor { !app.session.passwordWarning.value }
        more("Account")
        see("Your Dispatcharr password")
        tap("Try again")
        see("The passwords don't match")
        server.ownPassword = null
        tap("Try again")
        see("Connection established")
        see("Ana Silva")
        assert(!app.session.passwordsDiffer.value)
    }

    @Test fun `recordings are under More when the account may see them`() {
        signIn(companion = true)
        show()
        more("Recordings")
        see(if (server.companionRecordings.isEmpty()) "No recordings yet" else "Record")
    }

    @Test fun `Tailscale is offered at server setup, not at sign-in`() {
        show()
        app.session.start()
        see("Set up Receivarr")
        see("Tailscale VPN")
        await { app.session.saveServers(Servers(server.url, server.url)) }
        see("Sign in")
        assert(compose.onAllNodesWithText("Tailscale VPN").fetchSemanticsNodes().isEmpty())
    }

    @Test fun `where Tailscale can't run its switch can't be used`() {
        org.robolectric.shadows.ShadowBuild.setSupportedAbis(arrayOf("x86_64", "arm64-v8a"))
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        context.applicationInfo.nativeLibraryDir = "/data/app/x/lib/arm64"
        tv.receivarr.app.core.tailnet.Tailnet.init(context)
        show()
        app.session.start()
        see("Set up Receivarr")
        see("Not available in this version of the app")
        compose.onNode(androidx.compose.ui.test.isToggleable()).assertIsNotEnabled()
    }

    @Test fun `settings only show the connection, which can be tested or removed`() {
        signIn(companion = true)
        show()
        see("Sport TV 1")
        more("Settings")
        val context = compose.activity
        val companion = context.getString(tv.receivarr.core.R.string.settings_companion_title)
        see(companion)
        see("Tailscale VPN")
        // Off on a new install, and then it says nothing about a connection.
        assert(compose.onAllNodesWithText(context.getString(tv.receivarr.core.R.string.tailscale_connecting)).fetchSemanticsNodes().isEmpty())
        // Top to bottom: the servers with the companion and Tailscale, ..., then About.
        fun top(text: String) = compose.onAllNodesWithText(text, ignoreCase = true)[0].fetchSemanticsNode().positionInRoot.y
        assert(top(companion) < top("Tailscale VPN"))
        assert(top("Tailscale VPN") < top("Test connection"))
        assert(top("Test connection") < top(context.getString(tv.receivarr.core.R.string.nav_about)))
        assert(compose.onAllNodesWithText("Change").fetchSemanticsNodes().isEmpty())
        tap("Test connection")
        see("Dispatcharr: OK")
        tap("Remove")
        // The question is a window of its own: wait for its button beside the row's.
        waitFor("the question") {
            compose.mainClock.advanceTimeBy(200)
            compose.onAllNodes(hasText("Remove") and hasClickAction()).fetchSemanticsNodes().size == 2
        }
        compose.onAllNodes(hasText("Remove") and hasClickAction()).let { it[it.fetchSemanticsNodes().lastIndex] }.performSemanticsAction(SemanticsActions.OnClick)
        see("Set up Receivarr")
    }
}
