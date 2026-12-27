package tv.receivarr.app.core

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.LoadingInfo
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.trackselection.FixedTrackSelection
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.test.core.app.ApplicationProvider
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import tv.receivarr.app.core.player.PlayerFactory
import tv.receivarr.app.core.player.RewindHolder

/**
 * The real Media3 period on a real transport stream served as a live one (no length): going back
 * within what is held must not reopen the connection, and what is dropped follows the budget.
 */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RewindingSourceTest {
    private val server = MockWebServer()
    private var release: () -> Unit = {}

    @After fun tearDown() {
        release()
        server.close()
    }

    private fun idleUntil(what: String, done: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!done()) {
            shadowOf(Looper.getMainLooper()).idle()
            check(System.currentTimeMillis() < end) { "Timed out waiting for $what" }
            Thread.sleep(5)
        }
    }

    /** The stream, opened and loaded to its end through [holder]. */
    private fun open(holder: RewindHolder): MediaPeriod {
        val ts = javaClass.getResourceAsStream("/live.ts")!!.readBytes()
        server.enqueue(MockResponse.Builder().chunkedBody(Buffer().write(ts), 32 * 1024).build())
        server.start()
        val factory = PlayerFactory(ApplicationProvider.getApplicationContext(), startBuffer = { 500 })
        val source = factory.mediaSource(server.url("/live/1.ts").toString(), live = true, rewind = holder)
        var timeline: Timeline? = null
        val caller = MediaSource.MediaSourceCaller { _, t -> timeline = t }
        source.prepareSource(caller, PlayerId.UNSET, DefaultBandwidthMeter.getSingletonInstance(ApplicationProvider.getApplicationContext()))
        idleUntil("the timeline") { timeline != null }
        val allocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)
        val period = source.createPeriod(MediaSource.MediaPeriodId(timeline!!.getUidOfPeriod(0)), allocator, 0)
        var prepared = false
        period.prepare(
            object : MediaPeriod.Callback {
                override fun onPrepared(mediaPeriod: MediaPeriod) {
                    prepared = true
                }
                override fun onContinueLoadingRequested(s: MediaPeriod) {}
            },
            0,
        )
        release = {
            source.releasePeriod(period)
            source.releaseSource(caller)
        }
        val load = LoadingInfo.Builder().setPlaybackPositionUs(0).build()
        idleUntil("the tracks") { period.continueLoading(load); prepared }
        val groups = period.trackGroups
        val selections = Array(groups.length) { FixedTrackSelection(groups.get(it), 0) }
        period.selectTracks(
            Array(groups.length) { selections[it] }, BooleanArray(groups.length),
            arrayOfNulls<SampleStream>(groups.length), BooleanArray(groups.length), 0,
        )
        idleUntil("the whole stream") { period.continueLoading(load); period.bufferedPositionUs == C.TIME_END_OF_SOURCE }
        return period
    }

    @Test fun `going back within what is held does not reopen the stream`() {
        val period = open(RewindHolder(wantMs = 60_000, budget = 100_000_000))
        period.seekToUs(15_000_000)
        assertEquals(6_000_000, period.seekToUs(6_000_000))
        period.seekToUs(18_000_000)
        assertEquals(1, server.requestCount)
    }

    @Test fun `what is dropped behind the picture is gone, the rest is still there`() {
        val holder = RewindHolder(wantMs = 8_000, budget = 100_000_000)
        val period = open(holder)
        period.seekToUs(16_000_000)
        period.discardBuffer(16_000_000 - 8_000_000, true)
        assertEquals(8_000, holder.floorMs)
        period.seekToUs(holder.floorMs * 1_000 + 3_000_000)
        assertEquals(1, server.requestCount)
        assertTrue(holder.floorMs >= 8_000)
    }
}
