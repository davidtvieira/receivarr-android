package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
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
