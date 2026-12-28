package tv.receivarr.app.core

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.app.core.data.Parental
import tv.receivarr.app.support.AppTest

/** The PIN and the channels it locks. */
class ParentalTest : AppTest() {

    private fun lock(id: String) {
        app.parental.setPin("1234")
        waitFor { app.parental.hasPin }
        app.parental.setLocked(id, true)
        waitFor { id in app.parental.locked.value }
    }

    @Test fun `a locked channel plays only after the right PIN`() {
        signIn()
        lock("1")
        assertNotEquals("the PIN is not stored as typed", "1234", app.parental.pinHash.value)
        var played = 0
        app.parental.guard(channel("1")) { played++ }
        assertEquals(0, played)
        assertFalse(app.parental.submit("0000"))
        assertTrue(app.parental.submit("1234"))
        assertEquals(1, played)
        app.parental.guard(channel("1")) { played++ }
        assertEquals("asked once", 2, played)
        app.parental.relock()
        assertTrue(app.parental.needsPin(channel("1")))
    }

    @Test fun `wrong PINs in a row make the next one wait, longer each time, also after opening the app again`() {
        lock("1")
        var time = 1_000_000_000L
        fun parental() = Parental(app.settings, app.scope) { time }.also { p -> waitFor { p.hasPin } }
        val first = parental()
        first.ask { }
        repeat(4) { assertFalse(first.submit("0000")) }
        assertEquals(0, first.waitSeconds())
        assertFalse(first.submit("0000"))
        assertEquals(30, first.waitSeconds())
        assertFalse("right, but too soon", first.submit("1234"))
        waitFor { runBlocking { app.settings.pinTries.first() }.first == 5 }
        val second = parental()
        waitFor { second.waitSeconds() == 30 }
        time += 30_000
        second.ask { }
        assertFalse(second.submit("0000"))
        assertEquals(60, second.waitSeconds())
        time += 60_000
        assertTrue(second.submit("1234"))
        assertEquals(0, second.waitSeconds())
    }

    @Test fun `an open channel never asks`() {
        signIn()
        lock("1")
        var played = false
        app.parental.guard(channel("2")) { played = true }
        assertTrue(played)
    }

    @Test fun `cancelling keeps it locked, unlock-all opens everything until the app is left`() {
        signIn()
        lock("1")
        var cancelled = false
        app.parental.guard(channel("1"), onCancel = { cancelled = true }) { throw AssertionError("played") }
        app.parental.cancel()
        assertTrue(cancelled)
        app.parental.unlockAll()
        assertFalse(app.parental.needsPin(channel("1")))
        app.parental.relock()
        assertTrue(app.parental.needsPin(channel("1")))
    }

    @Test fun `removing the PIN unlocks every channel`() {
        signIn()
        lock("1")
        app.parental.setPin(null)
        waitFor { !app.parental.hasPin && app.parental.locked.value.isEmpty() }
    }

    @Test fun `a locked channel is never previewed`() {
        signIn()
        lock("1")
        app.playback.preview(channel("1"))
        assertEquals(null, app.playback.state.value.channel)
    }
}
