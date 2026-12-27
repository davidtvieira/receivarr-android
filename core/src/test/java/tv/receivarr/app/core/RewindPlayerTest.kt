package tv.receivarr.app.core

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.BaseRenderer
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.RenderersFactory
import androidx.test.core.app.ApplicationProvider
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tv.receivarr.app.core.player.PlayerFactory
import tv.receivarr.app.core.player.RewindHolder

/** A renderer that takes the samples as time passes and shows nothing: no decoders in a test. */
@OptIn(UnstableApi::class)
private class Drain(private val type: Int) : BaseRenderer(type) {
    private val format = FormatHolder()
    private val buffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
    private var readUs = Long.MIN_VALUE

    override fun getName() = "drain"
    override fun supportsFormat(f: Format) =
        RendererCapabilities.create(if (MimeTypes.getTrackType(f.sampleMimeType) == type) C.FORMAT_HANDLED else C.FORMAT_UNSUPPORTED_TYPE)
    override fun isReady() = true
    override fun isEnded() = false
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        if (readUs > positionUs + 2_000_000) readUs = Long.MIN_VALUE // the picture was moved back
        while (readUs < positionUs + 500_000) {
            buffer.clear()
            if (readSource(format, buffer, 0) != C.RESULT_BUFFER_READ || buffer.isEndOfStream) return
            readUs = buffer.timeUs
        }
    }
}

/**
 * The real player, with the app's buffering rules, on a real transport stream served as a live
 * one: back and forward inside local rewind keeps the one connection.
 */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RewindPlayerTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private var state: () -> String = { "" }

    private fun idleUntil(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 30_000_000_000
        while (!done()) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20)) // the player waits on the clock
            check(System.nanoTime() < end) { "Timed out waiting for $what: ${state()}" }
            Thread.sleep(5)
        }
    }

    @Test fun `going back and forward plays on from the same connection`() {
        MockWebServer().use { server ->
            val ts = javaClass.getResourceAsStream("/live.ts")!!.readBytes()
            server.enqueue(MockResponse.Builder().chunkedBody(Buffer().write(ts), 32 * 1024).build())
            server.start()
            val factory = PlayerFactory(context, startBuffer = { 500 })
            val renderers = RenderersFactory { _, _, _, _, _ -> arrayOf<Renderer>(Drain(C.TRACK_TYPE_VIDEO), Drain(C.TRACK_TYPE_AUDIO)) }
            val player = ExoPlayer.Builder(context, renderers).setLoadControl(factory.loadControl(60_000)).build()
            state = { "state ${player.playbackState}, at ${player.currentPosition}, buffered ${player.bufferedPosition}, ${player.playerError}" }
            val holder = RewindHolder(wantMs = 60_000, budget = 100_000_000)
            player.setMediaSource(factory.mediaSource(server.url("/live/1.ts").toString(), live = true, rewind = holder))
            player.playWhenReady = true
            player.prepare()
            idleUntil("the stream") { player.bufferedPosition > 18_000 }

            player.seekTo(15_000)
            idleUntil("playing from 15 s") { player.currentPosition in 15_200..17_500 }
            player.seekTo(4_000)
            idleUntil("playing from 4 s") { player.currentPosition in 4_200..7_000 }
            idleUntil("the buffer ahead to be seen again") { player.bufferedPosition > 18_000 }

            assertEquals(1, server.requestCount)
            assertNull(player.playerError)
            assertTrue(holder.bytes.get() > 0)
            player.release()
        }
    }
}
