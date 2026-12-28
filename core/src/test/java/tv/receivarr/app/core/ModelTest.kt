package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.data.isOffAir
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.AiringState
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.model.RecordingStorage
import tv.receivarr.app.core.model.state
import tv.receivarr.app.core.util.DAY_MS
import tv.receivarr.app.core.util.HOUR_MS
import tv.receivarr.app.core.util.MINUTE_MS
import tv.receivarr.app.core.util.fold
import tv.receivarr.app.core.util.isoMillis
import tv.receivarr.app.support.channel
import tv.receivarr.app.support.programme

/** Programmes, catch-up, the guide's lookups and the small shared helpers. */
class ModelTest {
    private val now = 10 * DAY_MS

    @Test fun `a programme knows where it stands`() {
        val p = programme(now - 15 * MINUTE_MS, now + 45 * MINUTE_MS)
        assertTrue(p.isLive(now))
        assertFalse(p.hasEnded(now))
        assertEquals(0.25f, p.progress(now), 0.001f)
        assertEquals(45, p.minutesLeft(now))
        assertFalse("its end belongs to the next one", p.isLive(p.end))
        assertEquals(1f, p.progress(now + DAY_MS), 0f)
    }

    @Test fun `catch-up holds a programme for the channel's days`() {
        val p = programme(now - 2 * DAY_MS, now - 2 * DAY_MS + HOUR_MS)
        assertTrue(channel("1", archiveDays = 3).canReplay(p, now))
        assertFalse(channel("1", archiveDays = 1).canReplay(p, now))
        assertFalse(channel("1").canReplay(p, now))
    }

    @Test fun `an airing is live, upcoming, replayable or ended`() {
        val ch = channel("1", archiveDays = 1)
        fun state(from: Long, to: Long, catchup: Boolean = true) = Airing(ch, programme(from, to)).state(now, catchup)
        assertEquals(AiringState.LIVE, state(now - 1, now + HOUR_MS))
        assertEquals(AiringState.UPCOMING, state(now + 1, now + HOUR_MS))
        assertEquals(AiringState.REPLAY, state(now - HOUR_MS, now - 1))
        assertEquals("catch-up off for the account", AiringState.ENDED, state(now - HOUR_MS, now - 1, catchup = false))
        assertEquals(AiringState.ENDED, state(now - 2 * DAY_MS, now - DAY_MS))
    }

    @Test fun `the guide finds what is on now and next`() {
        val ch = channel("1", epg = "one")
        val list = listOf(programme(0, 100, "a"), programme(100, 200, "b"), programme(300, 400, "c"))
        val data = TvData(channels = listOf(ch), guide = mapOf("one" to list))
        assertEquals("a", data.onNow(ch, 0)?.title)
        assertEquals("b", data.onNow(ch, 199)?.title)
        assertNull("a gap in the guide", data.onNow(ch, 250))
        assertNull(data.onNow(ch, 400))
        assertEquals("c", data.next(ch, 101)?.title)
        assertEquals(ch, data.channel("1"))
        assertEquals(emptyList<Any>(), data.programmes(channel("2", epg = null)))
    }

    @Test fun `placeholder slots count as off air`() {
        assertTrue(programme(0, 1, "Sem Emissão").isOffAir)
        assertTrue(programme(0, 1, " To Be Announced. ").isOffAir)
        assertFalse(programme(0, 1, "Off Air: the documentary").isOffAir)
    }

    @Test fun `search ignores case and accents`() {
        assertEquals("musica e acao", "Música e AÇÃO".fold())
    }

    @Test fun `dates without a zone are read as UTC`() {
        val utc = isoMillis("2026-01-02T03:04:05Z")
        assertEquals(utc, isoMillis("2026-01-02 03:04:05"))
        assertEquals(utc, isoMillis("2026-01-02T04:04:05+01:00"))
        assertNull(isoMillis(""))
        assertNull(isoMillis("soon"))
    }

    @Test fun `unknown recording states read as failed`() {
        assertEquals(RecordingStatus.RECORDING, RecordingStatus.from("recording"))
        assertEquals(RecordingStatus.UNKNOWN, RecordingStatus.from("unknown"))
        assertEquals(RecordingStatus.FAILED, RecordingStatus.from("exploded"))
        assertEquals(RecordingStatus.FAILED, RecordingStatus.from(null))
    }

    @Test fun `storage warns at ninety percent and is full at the limit`() {
        assertTrue(RecordingStorage(90, 100).nearlyFull)
        assertFalse(RecordingStorage(90, 100).full)
        assertTrue(RecordingStorage(100, 100).full)
        assertFalse("0 means no limit", RecordingStorage(100, 0).full)
    }
}
