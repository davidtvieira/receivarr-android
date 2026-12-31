package tv.receivarr.app.core

import tv.receivarr.app.core.data.categoryCounts
import tv.receivarr.core.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import tv.receivarr.app.core.data.Servers
import tv.receivarr.app.core.data.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.app.core.data.Accent
import tv.receivarr.app.core.data.BufferSize
import tv.receivarr.app.core.data.DeviceSettings
import tv.receivarr.app.core.data.DispatcharrVersion
import tv.receivarr.app.core.data.Look
import tv.receivarr.app.core.data.Stage
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.net.LoginError
import tv.receivarr.app.support.AppTest
import android.os.Looper
import java.time.Duration
import org.robolectric.Shadows.shadowOf
import androidx.test.core.app.ApplicationProvider

/** Start-up, the two modes, the version gate, what syncs and what is remembered. */
class SessionTest : AppTest() {

    @Test fun `any patch of the supported series is accepted`() {
        assertTrue(DispatcharrVersion.supports("0.35.0"))
        assertTrue(DispatcharrVersion.supports("0.35.9"))
        assertFalse(DispatcharrVersion.supports("0.36.0"))
        assertFalse(DispatcharrVersion.supports("0.3"))
    }

    @Test fun `a new install asks for the server`() {
        app.session.start()
        waitFor { app.session.stage.value == Stage.Setup }
    }

    @Test fun `signing in through the companion loads everything`() {
        signIn()
        waitFor("the session") { app.session.session.value != null }
        assertEquals(DvrAccess.MANAGE, app.session.session.value?.dvr)
        assertEquals(3, app.tv.data.value.channels.size)
        waitFor("the public IP") { app.session.publicIp.value != null }
        assertEquals(login, await { app.settings.credentials.first() })
    }

    @Test fun `the public IP and stream details come from Dispatcharr, with or without the companion`() {
        signIn()
        waitFor("the public IP") { app.session.publicIp.value != null }
        assertEquals(1080, await { app.session.streamInfo("1") }?.height)
        assertTrue(server.asked("GET", "/ip.json").isEmpty())
    }

    @Test fun `without the companion Dispatcharr is asked directly`() {
        signIn(companion = false)
        waitFor("the account details") { app.session.directSession.value != null }
        assertNull(app.session.session.value)
        assertEquals("Ana Silva", app.session.directSession.value?.account?.name)
        assertTrue(server.asked("POST", "/session").isEmpty())
    }

    @Test fun `the companion's extras can be switched off and on, keeping its address`() {
        signIn()
        waitFor("the companion session") { app.session.session.value != null }
        await { app.session.useCompanion(false) }
        assertNull(app.session.companion)
        assertNull(app.session.session.value)
        assertEquals(server.url, app.session.servers?.companion)
        waitFor("the account details from Dispatcharr") { app.session.directSession.value != null }
        await { app.session.useCompanion(true) }
        waitFor("the companion session again") { app.session.session.value != null }
    }

    @Test fun `switching the companion finishes even though the screen that asked is closed by it`() {
        signIn()
        listOf(false, true).forEach { on ->
            val screen = CoroutineScope(Dispatchers.Main.immediate + Job())
            // What Compose does: the loading screen replaces Settings, and its scope is cancelled.
            app.scope.launch(start = CoroutineStart.UNDISPATCHED) {
                app.session.stage.first { it == Stage.Starting }
                screen.cancel()
            }
            screen.launch { app.session.useCompanion(on) }
            waitFor("the app to be ready again") { !screen.isActive && app.session.stage.value == Stage.Ready }
            assertNull(app.toasts.current.value)
            assertEquals("the loading bar ends full", 1f, app.session.progress.value)
        }
        waitFor("the companion session") { app.session.session.value != null }
    }

    @Test fun `Simple mode and back to Dispatcharr never shows the other one's channels`() {
        signIn()
        app.session.signOut()
        waitFor { app.session.stage.value == Stage.SignIn }
        signIn(companion = false)
        val dispatcharr = app.tv.data.value.from
        await { app.session.addList(Servers(server.url, null, source = Source.XTREAM), login) }
        waitFor("the list") { app.session.stage.value == Stage.Ready && app.tv.data.value.channels.isNotEmpty() }
        assertTrue(app.tv.data.value.from.startsWith("XTREAM|"))
        app.session.signOut()
        waitFor { app.session.stage.value == Stage.Setup }
        signIn(companion = false)
        assertEquals(dispatcharr, app.tv.data.value.from)
    }

    @Test fun `an install where the companion stood in for Dispatcharr asks for Dispatcharr again`() {
        await { app.settings.saveServers(tv.receivarr.app.core.data.Servers(server.url, server.url)) }
        app.session.start()
        waitFor { app.session.stage.value == Stage.Setup }
    }

    @Test fun `a wrong password stays on sign-in and saves nothing`() {
        await { app.session.saveServers(tv.receivarr.app.core.data.Servers(server.url, null)) }
        val error = runCatching { await { app.session.signIn(login.copy(password = "no")) } }.exceptionOrNull()
        assertEquals(LoginError.WrongLogin, error)
        assertNull(await { app.settings.credentials.first() })
    }

    @Test fun `an XC password that isn't the Dispatcharr one still signs in, with a warning`() {
        server.ownPassword = "another"
        signIn(companion = false)
        waitFor("the warning") { app.session.passwordWarning.value }
        assertTrue(app.session.passwordsDiffer.value)
        assertEquals(Stage.Ready, app.session.stage.value)
        assertNull(app.session.directSession.value)
        // Closed, it stays on the account page; and Dispatcharr's login isn't asked over and over.
        app.session.closePasswordWarning()
        repeat(3) { await { app.session.refreshDirect() } }
        assertTrue(app.session.passwordsDiffer.value)
        assertFalse(app.session.passwordWarning.value)
        assertEquals(1, server.asked("POST", "/api/accounts/token/").size)
        // Asked by the viewer: once each time.
        await { app.session.refreshEverything() }
        assertTrue(app.session.passwordsDiffer.value)
        assertEquals(2, server.asked("POST", "/api/accounts/token/").size)
        // Made the same: Refresh finds out.
        server.ownPassword = null
        await { app.session.refreshEverything() }
        assertFalse(app.session.passwordsDiffer.value)
        assertEquals("Ana Silva", app.session.directSession.value?.account?.name)
    }

    @Test fun `no password warning when they are the same`() {
        signIn(companion = false)
        waitFor("the account details") { app.session.directSession.value != null }
        assertFalse(app.session.passwordsDiffer.value || app.session.passwordWarning.value)
    }

    @Test fun `the theme follows the device until one is picked`() {
        assertTrue(await { app.settings.look.first() }.system)
        await { app.settings.saveLook(Look(dark = true)) }
        assertFalse(await { app.settings.look.first() }.system)
    }

    @Test fun `an untested Dispatcharr version is warned about, not refused`() {
        server.version = "0.36.0"
        signIn()
        assertEquals(R.string.setup_unsupported_toast, app.toasts.current.value?.text?.id)
    }

    @Test fun `catch-up switched off for the account hides it everywhere`() {
        server.catchupEnabled = false
        signIn()
        waitFor("catch-up to be hidden") { app.tv.data.value.channels.none { it.hasArchive } }
    }

    @Test fun `signing out forgets the viewer`() {
        signIn()
        app.session.signOut()
        waitFor { app.session.stage.value == Stage.SignIn }
        assertTrue(app.tv.data.value.channels.isEmpty())
        assertNull(app.session.session.value)
        assertNull(await { app.settings.credentials.first() })
    }

    @Test fun `a password changed on the server signs out at the next check`() {
        signIn()
        server.password = "changed"
        await { app.session.refreshAccount() }
        waitFor { app.session.stage.value == Stage.SignIn }
    }

    @Test fun `favourites come from the companion and changes go back to it`() {
        server.profile = """{"favs":["2"],"favCats":["News"]}"""
        signIn()
        waitFor("the synced profile") { app.user.profile.favs == listOf("2") }
        assertEquals(listOf("News"), app.user.profile.favCats)
        assertTrue(app.user.toggleFavourite("1"))
        waitFor { app.user.profile.favs == listOf("2", "1") }
        waitFor("the upload") { server.profile.contains("\"1\"") }
        assertFalse(app.user.toggleFavourite("1"))
        waitFor { app.user.profile.favs == listOf("2") }
    }

    @Test fun `opened from its saved copy, the app has the favourites before a server answers`() {
        signIn(companion = false)
        app.user.toggleFavourite("2")
        app.user.setFavouriteCategories(listOf("Desporto"))
        waitFor { app.user.profile.favs == listOf("2") && app.user.profile.favCats == listOf("Desporto") }
        server.holding = "/"
        try {
            val again = CoreContainer(ApplicationProvider.getApplicationContext(), "1.0.0", "receivarr-tv", companion = companionProvider)
            again.session.start()
            waitFor("the app to open") { again.session.stage.value == Stage.Ready }
            assertEquals(listOf("2"), again.user.profile.favs)
            assertEquals(listOf("Desporto"), again.user.profile.favCats)
            again.scope.cancel()
        } finally {
            server.holding = null
        }
    }

    @Test fun `the app opens knowing the account and what it may do with recordings`() {
        listOf(true, false).forEach { companion ->
            signIn(companion)
            assertEquals("just signed in", DvrAccess.MANAGE, app.recordings.access.value)
            // The companion at another address than Dispatcharr's, or the app would ask for the servers again.
            await { app.settings.saveServers(Servers(server.url, if (companion) server.url.replace("localhost", "127.0.0.1") else null)) }
            // And started again, on its saved copy.
            val again = CoreContainer(ApplicationProvider.getApplicationContext(), "1.0.0", "receivarr-tv", companion = companionProvider)
            again.session.start()
            waitFor("the app to open") { again.session.stage.value == Stage.Ready }
            assertEquals("opened again", DvrAccess.MANAGE, again.recordings.access.value)
            assertTrue(again.session.account.value != null)
            again.scope.cancel()
        }
    }

    @Test fun `a login that is wrong by the time the app opens ends on sign-in`() {
        signIn(companion = false)
        server.password = "changed"
        val again = CoreContainer(ApplicationProvider.getApplicationContext(), "1.0.0", "receivarr-tv", companion = companionProvider)
        again.session.start()
        waitFor("sign-in") { again.session.stage.value == Stage.SignIn }
        repeat(20) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) }
        assertEquals(Stage.SignIn, again.session.stage.value)
        again.scope.cancel()
    }

    @Test fun `clearing the unused categories keeps the ones the guide has`() {
        signIn()
        val there = categoryCounts(app.tv.data.value.guide.values.asSequence().flatten()).first().first
        app.user.setFavouriteCategories(listOf("Curling", there))
        waitFor("the one that is gone") { await { app.unusedCategories.first() } == listOf("Curling") }
        app.clearCategories(listOf("Curling"))
        waitFor { app.user.profile.favCats == listOf(there) }
    }

    @Test fun `settings picked on another device are taken over, and changes here go to the server`() {
        server.profile = """{"theme":"light","accent":"blue","rewindStep":30,"stretch":false,"recents":["2"],"lastWatched":{"id":"2","start":100},"searches":["porto"]}"""
        signIn(companion = true)
        waitFor("the look") { await { app.settings.look.first() } == Look(false, Accent.OCEAN) }
        assertEquals(30, await { app.settings.rewindStepSec.first() })
        assertEquals(false, await { app.settings.stretchPictures.first() })
        assertEquals(listOf("porto"), await { app.settings.recentSearches.first() })
        assertEquals("2", app.user.data.value.lastWatched?.channelId)
        // Watched on another device meanwhile: what is opened here goes in front of it, neither is lost.
        server.profile = server.profile.replace("\"recents\":[\"2\"]", "\"recents\":[\"3\",\"2\"]")
        app.user.recordChannelOpened("1", 200)
        await { app.settings.saveRewindStep(10) }
        waitFor("the upload") { server.profile.contains("\"rewindStep\":10") }
        waitFor("both histories") { app.user.data.value.recents == listOf("1", "3", "2") }
        assertTrue(server.profile.contains("\"start\":200"))
        assertTrue(server.profile.contains("\"accent\":\"blue\""))
    }

    @Test fun `the first device gives the server its settings, and signing out forgets the searches`() {
        await { app.settings.saveLook(Look(dark = true, accent = Accent.AMBER)) }
        await { app.settings.addSearch("derby") }
        server.profile = "{}"
        signIn(companion = true)
        waitFor("the upload") { server.profile.contains("orange") && server.profile.contains("derby") }
        assertFalse("what was never picked is not sent", server.profile.contains("rewindStep"))
        app.session.signOut()
        waitFor { app.session.stage.value == Stage.SignIn }
        assertTrue(await { app.settings.recentSearches.first() }.isEmpty())
        assertTrue(server.profile.contains("derby"))
    }

    @Test fun `recently watched keeps the latest first and can be cleared`() {
        signIn()
        app.user.recordChannelOpened("1", 100)
        app.user.recordChannelOpened("2", null)
        app.user.recordChannelOpened("1", 200)
        waitFor { app.user.data.value.lastWatched?.programmeStart == 200L }
        assertEquals(listOf("1", "2"), app.user.data.value.recents)
        app.user.clearHistory()
        waitFor { app.user.data.value.recents.isEmpty() && app.user.data.value.lastWatched == null }
    }

    @Test fun `this TV's settings are remembered`() {
        val s = app.settings
        await { s.saveLook(Look(dark = false, accent = Accent.OCEAN)) }
        await { s.saveBufferSize(BufferSize.LARGE) }
        await { s.saveSleepMinutes(90) }
        await { s.saveRewindStep(30) }
        await { s.saveRefreshHours(6) }
        await { s.saveAutoFrameRate(true) }
        await { s.savePip(false) }
        await { s.saveAnimations(false) }
        assertEquals(true, await { s.livePreview.first() })
        await { s.saveLivePreview(false) }
        assertEquals(Look(false, Accent.OCEAN), await { s.look.first() })
        assertEquals(BufferSize.LARGE, await { s.bufferSize.first() })
        assertEquals(90, await { s.sleepMinutes.first() })
        assertEquals(30, await { s.rewindStepSec.first() })
        assertEquals(6, await { s.refreshHours.first() })
        assertEquals(true, await { s.autoFrameRate.first() })
        assertEquals(false, await { s.pip.first() })
        assertEquals(false, await { s.animations.first() })
        assertEquals(false, await { s.livePreview.first() })
    }

    @Test fun `a password changed in Dispatcharr is noticed on Refresh, with a companion too`() {
        signIn(companion = true)
        waitFor { app.session.session.value != null && app.session.directSession.value != null }
        val asked = server.asked("POST", "/api/accounts/token/").size
        server.ownPassword = "another"
        await { app.session.refreshDirect() }
        assertEquals("not asked by itself", asked, server.asked("POST", "/api/accounts/token/").size)
        assertFalse(app.session.passwordsDiffer.value)
        await { app.session.refreshEverything() }
        assertTrue(app.session.passwordsDiffer.value)
        assertEquals(null, app.session.session.value)
        assertEquals(null, app.session.directSession.value)
        server.ownPassword = null
        await { app.session.refreshEverything() }
        waitFor { app.session.session.value != null && app.session.directSession.value != null }
        assertFalse(app.session.passwordsDiffer.value)
    }

    @Test fun `recent searches keep eight, newest first, without repeats`() {
        (1..9).forEach { n -> await { app.settings.addSearch("q$n") } }
        await { app.settings.addSearch("Q5") }
        val list = await { app.settings.recentSearches.first() }
        assertEquals(8, list.size)
        assertEquals(listOf("Q5", "q9", "q8"), list.take(3))
    }

    @Test fun `the language choice is kept, and empty means the TV's own`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        assertNull(DeviceSettings.language(context))
        app.settings.setLanguageChoice("pt")
        assertEquals("pt", DeviceSettings.language(context))
    }
}
