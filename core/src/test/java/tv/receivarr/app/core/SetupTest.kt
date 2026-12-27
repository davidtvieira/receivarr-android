package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.receivarr.core.R
import tv.receivarr.app.core.data.Stage
import tv.receivarr.app.core.net.LoginError
import tv.receivarr.app.support.AppTest
import tv.receivarr.app.core.screen.Check
import tv.receivarr.app.core.screen.ServerKind
import tv.receivarr.app.core.screen.SetupViewModel
import tv.receivarr.app.core.screen.SetupStep
import tv.receivarr.app.core.screen.SignInViewModel
import tv.receivarr.app.core.screen.canGoOn
import tv.receivarr.app.core.screen.candidates

/** First run: finding the server from what was typed, and signing in. */
class SetupTest : AppTest() {

    @Test fun `an address is tried as typed, with the usual port and scheme filled in`() {
        val c = ServerKind.COMPANION
        assertEquals(listOf("http://tv.lan:8998", "http://tv.lan", "https://tv.lan:8998", "https://tv.lan"), candidates(" tv.lan ", c))
        assertEquals("http://192.168.1.2:9191", candidates("192.168.1.2", ServerKind.DISPATCHARR)?.first())
        assertEquals(listOf("https://host:443"), candidates("https://host:443/login", c))
        assertEquals(listOf("http://host:1", "https://host:1"), candidates("host:1", c))
        for (bad in listOf("", "   ", "not a url!", "host:99999", "host:abc")) assertNull(bad, candidates(bad, c))
    }

    private fun setup() = SetupViewModel(app.settings, app.session, app.toasts)

    /** The form with "Use as Dispatcharr" on and a login typed in. */
    private fun dispatcharr() = setup().apply {
        setSimple(false)
        setUsername(login.username)
        setPassword(login.password)
    }

    @Test fun `connecting finds Dispatcharr, signs in and saves it with no companion`() {
        val vm = dispatcharr()
        vm.setAddress(server.url.removePrefix("http://"))
        vm.connect()
        waitFor("signed in") { app.session.stage.value == Stage.Ready }
        assertEquals(server.url, app.session.servers?.dispatcharr)
        assertNull(app.session.servers?.companion)
    }

    @Test fun `a companion address is saved with it, switched on`() {
        val vm = dispatcharr()
        vm.setAddress(server.url)
        vm.setCompanion(server.url)
        vm.connect()
        waitFor("signed in") { app.session.stage.value == Stage.Ready }
        assertEquals(server.url, app.session.servers?.dispatcharr)
        assertEquals(server.url, app.session.servers?.active)
    }

    @Test fun `a companion that does not answer is refused, and nothing is saved`() {
        val vm = dispatcharr()
        vm.setAddress(server.url)
        vm.setCompanion("http://127.0.0.1:1")
        vm.connect()
        waitFor { app.toasts.current.value?.text?.id == R.string.setup_companion_fail }
        assertNull(app.session.servers)
        assertEquals(Check.NotFound, vm.state.value.companionCheck)
    }

    @Test fun `an untested version is warned about and connected`() {
        server.version = "0.36.0"
        val vm = dispatcharr()
        vm.setAddress(server.url)
        vm.connect()
        waitFor { app.session.stage.value == Stage.Ready }
        waitFor { app.toasts.current.value?.text?.id == R.string.setup_unsupported_toast }
    }

    @Test fun `the steps go from Tailscale to the server, which needs the login too, and back`() {
        val vm = setup()
        vm.setSimple(false)
        vm.next()
        assertEquals(SetupStep.SERVER, vm.state.value.step)
        vm.setAddress(server.url)
        assertEquals(false, vm.state.value.canGoOn)
        assertEquals(true, vm.back())
        assertEquals(false, vm.back())
        assertNull(app.session.servers)
        vm.setUsername(login.username)
        vm.setPassword(login.password)
        vm.next()
        vm.next()
        waitFor("signed in") { app.session.stage.value == Stage.Ready }
    }

    @Test fun `a wrong password keeps nothing`() {
        val vm = dispatcharr()
        vm.setAddress(server.url)
        vm.setPassword("no")
        vm.connect()
        waitFor { app.toasts.current.value?.text?.id == R.string.err_wrong_login }
        assertNull(app.session.servers)
    }

    @Test fun `nonsense is refused without asking anyone`() {
        val vm = dispatcharr()
        vm.setAddress("no good!")
        vm.check()
        assertEquals(Check.Invalid, vm.state.value.check)
        assertEquals(0, server.requests.size)
    }

    @Test fun `setup opened from sign-in can be left, the first one cannot`() {
        app.session.openSetup()
        assertEquals(false, app.session.canCloseSetup)
        await { app.session.saveServers(tv.receivarr.app.core.data.Servers(server.url, null)) }
        SignInViewModel(app.session, app.toasts).changeServers()
        assertEquals(Stage.Setup, app.session.stage.value)
        setup().close()
        assertEquals(Stage.SignIn, app.session.stage.value)
    }

    @Test fun `a failed sign-in says why`() {
        await { app.session.saveServers(tv.receivarr.app.core.data.Servers(server.url, null)) }
        val vm = SignInViewModel(app.session, app.toasts)
        vm.setUsername("ana")
        vm.setPassword("no")
        vm.signIn()
        waitFor { vm.state.value.error == LoginError.WrongLogin }
        assertEquals(R.string.err_wrong_login, app.toasts.current.value?.text?.id)
        vm.setPassword("secret")
        vm.signIn()
        waitFor { app.session.stage.value == Stage.Ready }
    }
}
