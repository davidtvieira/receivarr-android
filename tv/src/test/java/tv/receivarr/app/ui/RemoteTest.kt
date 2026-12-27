package tv.receivarr.app.ui

import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.ACTION_UP
import android.view.KeyEvent.KEYCODE_5
import android.view.KeyEvent.KEYCODE_BACK
import android.view.KeyEvent.KEYCODE_CHANNEL_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_CENTER
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import androidx.compose.ui.input.key.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.app.support.AppTest
import tv.receivarr.app.ui.player.PlayerKeys
import tv.receivarr.app.ui.player.PlayerUi
import tv.receivarr.app.ui.player.Zapper

/** The remote on the player: what each key opens, zapping and stepping back. */
class RemoteTest : AppTest() {
    private val ui = PlayerUi().apply { overlay = false }
    private var closed = false
    private val zapper by lazy { Zapper(app.playback, app.multiview, { app.tv.data.value.channels }, ui) }
    private val keys by lazy { PlayerKeys(ui, zapper, app.playback, app.multiview) { closed = true } }

    private fun press(code: Int) {
        keys.onKey(KeyEvent(android.view.KeyEvent(ACTION_DOWN, code)), retryShown = false, airing = null)
        keys.onKey(KeyEvent(android.view.KeyEvent(ACTION_UP, code)), retryShown = false, airing = null)
    }

    private fun watch() {
        signIn()
        app.playback.play(channel("1"))
        waitFor { app.playback.state.value.channel != null }
    }

    @Test fun `OK goes from the picture to the banner to the controls, Back steps out`() {
        watch()
        assertTrue("no menu on entering", !ui.overlay)
        press(KEYCODE_DPAD_CENTER)
        assertTrue(ui.overlay)
        press(KEYCODE_DPAD_CENTER)
        assertTrue(ui.controls)
        press(KEYCODE_BACK)
        assertTrue(!ui.controls && ui.overlay)
        press(KEYCODE_BACK)
        assertTrue(!ui.overlay && !closed)
        press(KEYCODE_BACK)
        assertTrue(closed)
    }

    @Test fun `Left opens the channel list, and Back closes it a level at a time`() {
        watch()
        press(KEYCODE_DPAD_LEFT)
        assertTrue(ui.panel)
        ui.panelCategories = true
        press(KEYCODE_BACK)
        assertTrue(ui.panel && !ui.panelCategories)
        press(KEYCODE_BACK)
        assertTrue(!ui.panel)
    }

    @Test fun `Right shows the details of what is on`() {
        watch()
        val airing = tv.receivarr.app.core.model.Airing(channel("1"), app.tv.data.value.programmes(channel("1"))[1])
        keys.onKey(KeyEvent(android.view.KeyEvent(ACTION_DOWN, KEYCODE_DPAD_RIGHT)), retryShown = false, airing = airing)
        assertEquals(airing, ui.details)
    }

    @Test fun `Up and Down move through the channels and tune once the presses stop`() {
        watch()
        press(KEYCODE_DPAD_UP)
        press(KEYCODE_DPAD_UP)
        assertEquals("3", zapper.target?.id)
        press(KEYCODE_DPAD_DOWN)
        press(KEYCODE_CHANNEL_DOWN)
        press(KEYCODE_CHANNEL_DOWN)
        assertEquals("wraps round", "3", zapper.target?.id)
        assertEquals("nothing tuned yet", "1", app.playback.state.value.channel?.id)
        await { zapper.tuneWhenSettled() }
        waitFor { app.playback.state.value.channel?.id == "3" }
        assertNull(zapper.target)
        assertTrue("no menu over the loading", !ui.overlay)
    }

    @Test fun `Back cancels a change still waiting, and numbers are typed`() {
        watch()
        press(KEYCODE_DPAD_UP)
        assertNotNull(zapper.target)
        press(KEYCODE_BACK)
        assertNull(zapper.target)
        press(KEYCODE_5)
        press(KEYCODE_5)
        assertEquals("55", ui.typed)
        press(KEYCODE_BACK)
        assertEquals("", ui.typed)
    }
}
