package tv.receivarr.app.core

import androidx.media3.common.Player
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.core.R
import tv.receivarr.app.core.player.FrameRateMeter
import tv.receivarr.app.core.player.MvLayout
import tv.receivarr.app.core.player.limitRefusal
import tv.receivarr.app.core.util.MINUTE_MS
import tv.receivarr.app.support.AppTest

/** Tuning, the stream limit, catch-up and rewind, multiview, and reading the frame rate. */
class PlayerTest : AppTest() {
    private val now get() = System.currentTimeMillis()

    private fun tune(id: String) {
        app.playback.play(channel(id))
        waitFor("channel $id to open") { app.playback.state.value.channel?.id == id }
    }

    @Test fun `playing a channel remembers it and keeps the list to zap through`() {
        signIn()
        tune("1")
        assertNull(app.playback.state.value.replayFrom)
        assertEquals(3, app.playback.state.value.order.size)
        waitFor { app.user.data.value.recents == listOf("1") }
        app.playback.stop()
        assertNull(app.playback.state.value.channel)
    }

    @Test fun `at the stream limit nothing opens and the viewer is told`() {
        server.maxConnections = 1
        server.activeConnections = 1
        signIn()
        app.playback.play(channel("1"))
        waitFor("the limit toast") { app.toasts.current.value?.text?.id == R.string.player_limit }
        assertNull(app.playback.state.value.channel)
    }

    @Test fun `replay starts where asked, rewinding to now goes back to live`() {
        signIn()
        val programme = app.tv.data.value.programmes(channel("1")).first()
        app.playback.replay(channel("1"), programme, offsetMs = 5 * MINUTE_MS)
        waitFor { app.playback.state.value.replayFrom == programme.start + 5 * MINUTE_MS }
        app.playback.rewindTo(now)
        waitFor { app.playback.state.value.channel != null && app.playback.state.value.replayFrom == null }
        app.playback.rewindTo(now - 10 * MINUTE_MS)
        waitFor { app.playback.state.value.replayFrom != null }
        app.playback.goLive()
        waitFor { app.playback.state.value.replayFrom == null }
    }

    @Test fun `the dot dragged back and returned to live leaves the stream alone`() {
        signIn()
        server.holding = "/live/" // a stream that neither plays nor fails
        try {
            tune("1")
            fun opened() = server.requests.count { it.path.startsWith("/live/") }
            waitFor("the stream") { opened() == 1 }
            app.playback.seekBar(now, now)
            app.playback.seekBar(now - 10_000, now)
            waitFor("nothing more to do") { app.playback.state.value.channel != null }
            assertEquals(Player.STATE_BUFFERING, app.playback.player.playbackState)
            assertEquals(1, opened())
        } finally {
            server.holding = null
        }
        app.playback.stop()
    }

    @Test fun `a replay that breaks goes on from where it was, not from its start`() {
        signIn()
        val programme = app.tv.data.value.programmes(channel("1")).first()
        app.playback.replay(channel("1"), programme, offsetMs = 5 * MINUTE_MS)
        fun opened() = server.requests.filter { "timeshift" in it.path }.map { it.path }
        waitFor("a second try") { opened().size >= 2 }
        assertEquals(1, opened().distinct().size)
        assertEquals(programme.start + 5 * MINUTE_MS, app.playback.position())
        app.playback.stop()
    }

    @Test fun `an extra screen whose stream fails is opened again`() {
        server.maxConnections = 4
        signIn()
        tune("1")
        waitFor("the account") { app.session.account.value != null }
        app.multiview.setLayout(MvLayout.PIP)
        app.multiview.place(1, channel("2"))
        waitFor("a second try") { server.requests.count { it.path.startsWith("/live/") && "/2." in it.path } >= 2 }
        app.multiview.close()
    }

    @Test fun `local rewind turned on while watching is there from the next channel`() {
        signIn()
        tune("1")
        assertEquals(false, app.playback.keeps.value)
        val before = app.playback.player
        runBlocking { app.settings.saveLocalRewind(60) }
        waitFor("the setting") { app.localRewind.value == 60 }
        tune("2")
        waitFor("a player that keeps") { app.playback.keeps.value }
        assertTrue(app.playback.player !== before)
        assertTrue(app.playback.canRewind)
        app.playback.stop()
        assertEquals(false, app.playback.keeps.value)
    }

    @Test fun `a short step back from live opens the archive, a step forward stays live`() {
        signIn()
        tune("1")
        app.playback.skip(5_000)
        assertNull(app.playback.state.value.replayFrom)
        app.playback.skip(-5_000)
        waitFor("the archive") { app.playback.state.value.replayFrom != null }
        assertTrue(now - app.playback.state.value.replayFrom!! >= 20_000)
    }

    @Test fun `Home's preview is not watching, and Watch keeps its stream`() {
        signIn()
        app.playback.preview(channel("1"))
        waitFor { app.playback.state.value.preview && app.playback.state.value.channel?.id == "1" }
        assertEquals(0f, app.playback.player.volume)
        app.playback.play(channel("1"))
        waitFor { !app.playback.state.value.preview }
        assertEquals(1f, app.playback.player.volume)
        app.playback.preview(channel("2"))
        assertEquals("a preview never replaces what is watched", "1", app.playback.state.value.channel?.id)
    }

    @Test fun `multiview has as many screens as the account has streams`() {
        server.maxConnections = 4
        signIn()
        tune("1")
        waitFor("the account") { app.session.account.value != null }
        assertEquals(4, app.multiview.maxScreens)
        app.multiview.setLayout(MvLayout.GRID)
        assertEquals(1, app.multiview.state.value.active)
        app.multiview.place(1, channel("2"))
        assertEquals("2", app.multiview.state.value.extras[0]?.id)
        assertNotNull(app.multiview.player(1))
        app.multiview.zap(1, app.tv.data.value.channels, 1)
        assertEquals("3", app.multiview.state.value.extras[0]?.id)
        app.multiview.setActive(9)
        assertEquals(3, app.multiview.state.value.active)
        app.multiview.setLayout(MvLayout.SINGLE)
        assertNull(app.multiview.player(1))
        app.multiview.close()
        assertEquals(MvLayout.SINGLE, app.multiview.state.value.layout)
    }

    @Test fun `on three streams the grid has three screens, on one there is no multiview`() {
        server.maxConnections = 3
        signIn()
        tune("1")
        waitFor("the account") { app.session.account.value != null }
        app.multiview.setLayout(MvLayout.GRID)
        assertEquals(2, app.multiview.state.value.extras.size)
        app.multiview.place(3, channel("2"))
        assertNull(app.multiview.player(3))
        app.multiview.close()
    }

    @Test fun `a full account or provider is told apart from a broken stream`(): Unit = runBlocking {
        server.failOnce["/live/x"] = 429
        assertEquals(R.string.player_limit, limitRefusal("${server.url}/live/x", 2)?.id)
        assertNull(limitRefusal("${server.url}/live/x", 2))
    }

    @Test fun `the frame rate is read from the frames' times`() {
        fun measure(fps: Double): Double {
            val meter = FrameRateMeter()
            repeat(200) { meter.add((it * 1_000_000 / fps).toLong()) }
            return meter.fps.value
        }
        assertEquals(25.0, measure(25.0), 0.0)
        assertEquals(50.0, measure(50.0), 0.0)
        assertEquals(30000.0 / 1001, measure(29.97), 0.0)
        assertEquals("not a standard rate: unknown", 0.0, measure(17.0), 0.0)
        val meter = FrameRateMeter().apply { repeat(100) { add(it * 40_000L) } }
        assertTrue(meter.fps.value > 0)
        meter.reset()
        assertEquals(0.0, meter.fps.value, 0.0)
    }
}
