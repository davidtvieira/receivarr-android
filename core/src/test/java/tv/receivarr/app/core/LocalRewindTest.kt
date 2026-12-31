package tv.receivarr.app.core

import tv.receivarr.app.core.player.stepInside
import tv.receivarr.app.core.player.skipPlan
import tv.receivarr.app.core.player.Skip
import tv.receivarr.app.core.player.LocalRewind
import tv.receivarr.app.core.player.behindLabel
import tv.receivarr.app.core.player.liveBadge
import tv.receivarr.app.core.player.LiveBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.app.core.player.LiveEdge
import tv.receivarr.app.core.player.PauseLag
import tv.receivarr.app.core.player.RewindHolder
import tv.receivarr.app.core.player.keepMs
import tv.receivarr.app.core.player.rewindBudgetBytes

/** Local rewind's arithmetic: what is kept, how far behind the viewer is, and the bar. */
class LocalRewindTest {
    @Test fun `keeps what was asked while it fits, less at high bitrates`() {
        assertEquals(120_000, keepMs(120_000, 5_000, 500_000, 120_000_000))
        assertEquals(120_000, keepMs(300_000, 0, 1_000_000, 120_000_000))
        assertEquals(20_000, keepMs(300_000, 100_000, 1_000_000, 120_000_000))
        assertEquals(15_000, keepMs(300_000, 500_000, 1_000_000, 120_000_000))
    }

    @Test fun `the budget follows the app's memory, with a ceiling`() {
        assertEquals((200L shl 20) * 35 / 100, rewindBudgetBytes(200L shl 20), 1)
        assertEquals(220L shl 20, rewindBudgetBytes(4L shl 30))
    }

    private fun assertEquals(a: Long, b: Long, within: Long) = assertTrue("$a vs $b", kotlin.math.abs(a - b) <= within)

    @Test fun `the holder drops more than asked when the stream is heavy`() {
        val holder = RewindHolder(wantMs = 120_000, budget = 60_000_000)
        holder.bytes.set(200_000_000) // 200 s at 1 MB/s: only 60 s fit
        val to = holder.discardTo(positionUs = 80_000_000, bufferedUs = 200_000_000)
        assertEquals(140_000_000, to)
        assertEquals(140_000, holder.floorMs)
    }

    @Test fun `the holder keeps what was asked when it fits`() {
        val holder = RewindHolder(wantMs = 60_000, budget = 200_000_000)
        holder.bytes.set(50_000_000)
        assertEquals(40_000_000, holder.discardTo(positionUs = 40_000_000, bufferedUs = 101_000_000))
    }

    private fun edge(vararg looks: Triple<Long, Long, Boolean>) = LiveEdge().also { e -> looks.forEach { e.look(it.first, it.second, it.third) } }
    private fun at(time: Long, end: Long, paused: Boolean = false) = Triple(time, end, paused)

    @Test fun `video waiting ahead of the picture is still live`() {
        assertEquals(0L, edge(at(0, 12_000), at(1_000, 14_000), at(2_000, 15_000)).lagMs)
    }

    @Test fun `jumping back or pausing puts the viewer behind by what is beyond the usual margin`() {
        assertEquals(5_000L, edge(at(50_000, 51_000), at(46_000, 52_000)).lagMs)
        assertEquals(9_000L, edge(at(50_000, 51_000), at(50_000, 56_000, true), at(51_000, 61_000)).lagMs)
    }

    @Test fun `back at the edge, or after the stream starts again, is live`() {
        assertEquals(0L, edge(at(50_000, 51_000), at(40_000, 52_000), at(52_500, 53_000)).lagMs)
        val restarted = edge(at(50_000, 51_000), at(40_000, 52_000))
        restarted.reset()
        assertEquals(0L, restarted.look(0, 2_000, false))
    }

    @Test fun `a jump says at once how far behind it left the viewer, and the next look agrees`() {
        val e = edge(at(50_000, 51_000))
        e.jumped(20_000, 30_000)
        assertEquals(30_000L, e.lagMs)
        assertEquals(30_000L, e.look(21_000, 52_000, false))
        e.jumped(51_000, 0)
        assertEquals(0L, e.look(52_000, 53_000, false))
    }

    private val held = LocalRewind(wantMs = 120_000, backMs = 60_000, lagMs = 20_000)

    @Test fun `rewind and forward move within what is held`() {
        assertEquals(Skip.Held(50_000), skipPlan(-30_000, held, catchUp = false))
        assertEquals(Skip.Held(10_000), skipPlan(10_000, held, catchUp = false))
        assertEquals(Skip.ToLive, skipPlan(30_000, held, catchUp = false))
        assertEquals(Skip.Stay, skipPlan(-1_000, held.copy(lagMs = 0), catchUp = false))
    }

    @Test fun `past what is held goes to catch-up, or stops at the oldest`() {
        assertEquals(Skip.CatchUp(320_000), skipPlan(-300_000, held, catchUp = true))
        assertEquals(Skip.Held(80_000), skipPlan(-300_000, held, catchUp = false))
        assertEquals(Skip.Stay, skipPlan(-30_000, held.copy(backMs = 0, lagMs = 80_000), catchUp = false))
    }

    @Test fun `the marker is the same for any rewind, and another for a past programme`() {
        assertEquals(LiveBadge.LIVE, liveBadge(replaying = false, rewound = false, lagMs = 0))
        assertEquals(LiveBadge.REWOUND, liveBadge(replaying = false, rewound = false, lagMs = 5_000))
        assertEquals(LiveBadge.REWOUND, liveBadge(replaying = true, rewound = true, lagMs = 0))
        assertEquals(LiveBadge.REPLAY, liveBadge(replaying = true, rewound = false, lagMs = 0))
    }

    @Test fun `with local rewind off, a pause is what puts the viewer behind`() {
        val lag = PauseLag()
        assertEquals(0L, lag.look(0, false))
        assertEquals(0L, lag.look(10_000, true))
        assertEquals(30_000L, lag.look(40_000, true))
        assertEquals(35_000L, lag.look(45_000, false))
        assertEquals(35_000L, lag.look(90_000, false))
        lag.caughtUp(5_000)
        assertEquals(30_000L, lag.look(91_000, false))
        assertEquals(30_000L, lag.look(92_000, true))
        lag.caughtUp(5_000)
        assertEquals(26_000L, lag.look(93_000, true))
        lag.reset()
        assertEquals(0L, lag.look(94_000, false))
    }

    @Test fun `how far behind reads in seconds under a minute, in hours from one`() {
        assertEquals("−6 h", behindLabel(6 * 3_600_000L))
        assertEquals("−1 h 5 min", behindLabel(65 * 60_000L))
        assertEquals("−1 min", behindLabel(59_800))
        assertEquals("−30 s", behindLabel(30_200))
        assertEquals("−2 min", behindLabel(118_000))
    }

    @Test fun `the step inside its button is short`() {
        assertEquals("30s", stepInside(30))
        assertEquals("5m", stepInside(300))
    }
}
