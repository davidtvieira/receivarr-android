package tv.receivarr.app.core.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.StreamKey
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SequenceableLoader
import androidx.media3.exoplayer.source.WrappingMediaSource
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import java.util.concurrent.atomic.AtomicLong
import tv.receivarr.app.core.ui.durationLabel

/*
 * Local rewind: the last minutes of the live stream, kept in memory as they arrive, to go back on
 * any channel without the provider's catch-up. The same stream, so no other connection. It starts
 * when the channel is opened and goes with it.
 */

/** What can be gone back to on the live channel being watched. */
data class LocalRewind(
    /** The length chosen in Settings. */
    val wantMs: Long,
    /** Held behind the picture on screen. */
    val backMs: Long,
    /** How far behind live the picture is; 0 = live. */
    val lagMs: Long,
    /** The video normally waiting ahead of the picture while live. */
    val marginMs: Long = 0,
) {
    /** Held behind live, all of it. */
    val keptMs: Long get() = backMs + lagMs
}

/** The share of the app's memory the kept video may use (needs `largeHeap` to amount to much). */
fun rewindBudgetBytes(maxMemory: Long = Runtime.getRuntime().maxMemory()): Long = (maxMemory * 0.35).toLong().coerceAtMost(220L shl 20)

/**
 * How much to keep behind the picture: what was asked, or what fits in [budget] together with the
 * [aheadMs] not yet watched, at the stream's [bytesPerSec] (0 = not yet known, taken as 8 Mbps).
 */
fun keepMs(wantMs: Long, aheadMs: Long, bytesPerSec: Long, budget: Long): Long {
    val fitsMs = budget * 1_000 / (if (bytesPerSec > 0) bytesPerSec else 1_000_000L)
    return (fitsMs - aheadMs.coerceAtLeast(0)).coerceAtMost(wantMs).coerceAtLeast(MIN_KEEP_MS)
}

private const val MIN_KEEP_MS = 15_000L

/**
 * How far behind live the viewer is. A live stream always has some video waiting ahead of the
 * picture, so the buffer's end is not "live": while they watch along, what is ahead is the normal
 * margin; once they pause or jump back, anything beyond that margin is how far behind they are.
 */
class LiveEdge {
    private var left = false
    private var lastTime = Long.MIN_VALUE
    var marginMs = 0L
        private set
    var lagMs = 0L
        private set

    /** One look at the player: the picture's [time], the buffer's [end], and whether it is paused. */
    fun look(time: Long, end: Long, paused: Boolean): Long {
        val ahead = (end - time).coerceAtLeast(0)
        val gone = lastTime != Long.MIN_VALUE && (left || paused || time < lastTime - 1_500)
        val lag = if (gone) (ahead - marginMs).coerceAtLeast(0) else 0
        left = gone && (paused || lag >= 2_000)
        if (!left) marginMs = ahead
        lagMs = if (left) lag else 0
        lastTime = time
        return lagMs
    }

    /** The player was just moved to [time], [behindMs] behind live (0 = to live), on purpose. */
    fun jumped(time: Long, behindMs: Long) {
        left = behindMs > 0
        lagMs = behindMs.coerceAtLeast(0)
        lastTime = time
    }

    fun reset() {
        left = false
        lastTime = Long.MIN_VALUE
        marginMs = 0
        lagMs = 0
    }
}

/** The same with local rewind off: pausing is all that leaves live then, and the stream goes on from where it was. */
class PauseLag {
    private var before = 0L
    private var since: Long? = null

    /** How far behind live at [now], [paused] or playing. */
    fun look(now: Long, paused: Boolean): Long {
        val from = since
        if (paused && from == null) since = now
        if (!paused && from != null) { before += now - from; since = null }
        val lag = before + (since?.let { now - it } ?: 0)
        return if (lag < 2_000) 0 else lag
    }

    /** The picture was moved [ms] towards live. */
    fun caughtUp(ms: Long) { before -= ms }

    fun reset() {
        before = 0
        since = null
    }
}

/** One live stream's share of local rewind: how long was asked, what has arrived, and how far back it still holds. */
class RewindHolder(val wantMs: Long, private val budget: Long) {
    val bytes = AtomicLong()

    /** Nothing before this is held any more, in the player's own time. */
    @Volatile var floorMs = 0L
        private set

    /**
     * The player asks to drop what is before [positionUs] (the picture less [wantMs]); at high
     * bitrates less than that fits, so more is dropped. [bufferedUs]: how far the stream has arrived.
     * Returns what to drop before.
     */
    fun discardTo(positionUs: Long, bufferedUs: Long): Long {
        val playUs = positionUs + wantMs * 1_000
        val loadedMs = bufferedUs / 1_000
        val perSec = if (loadedMs >= 3_000) bytes.get() * 1_000 / loadedMs else 0
        val ahead = if (bufferedUs > playUs) (bufferedUs - playUs) / 1_000 else 0
        val to = maxOf(positionUs, playUs - keepMs(wantMs, ahead, perSec, budget) * 1_000)
        if (to > floorMs * 1_000) floorMs = to / 1_000
        return to
    }
}

/** Counts the bytes of the stream as they arrive, for its bitrate. */
@OptIn(UnstableApi::class)
class MeteredSource(private val inner: DataSource, private val holder: RewindHolder) : DataSource by inner {
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        inner.read(buffer, offset, length).also { if (it > 0) holder.bytes.addAndGet(it.toLong()) }

    override fun getResponseHeaders(): Map<String, List<String>> = inner.responseHeaders
}

/** [inner] with what is kept behind the picture trimmed to what fits (see [RewindHolder]). */
@OptIn(UnstableApi::class)
class RewindingSource(inner: MediaSource, private val holder: RewindHolder) : WrappingMediaSource(inner) {
    override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
        RewindingPeriod(super.createPeriod(id, allocator, startPositionUs), holder)

    override fun releasePeriod(mediaPeriod: MediaPeriod) = super.releasePeriod((mediaPeriod as RewindingPeriod).inner)
}

/** [inner] as it is, but for [discardBuffer]. */
@OptIn(UnstableApi::class)
class RewindingPeriod(val inner: MediaPeriod, private val holder: RewindHolder) : MediaPeriod by inner {
    override fun prepare(callback: MediaPeriod.Callback, positionUs: Long) {
        inner.prepare(
            object : MediaPeriod.Callback {
                override fun onPrepared(mediaPeriod: MediaPeriod) = callback.onPrepared(this@RewindingPeriod)
                override fun onContinueLoadingRequested(source: MediaPeriod) = callback.onContinueLoadingRequested(this@RewindingPeriod)
            },
            positionUs,
        )
    }

    override fun discardBuffer(positionUs: Long, toKeyframe: Boolean) {
        val buffered = inner.bufferedPositionUs
        inner.discardBuffer(holder.discardTo(positionUs, if (buffered == C.TIME_END_OF_SOURCE) 0 else buffered), toKeyframe)
    }

    // Java's default methods are not delegated by Kotlin: passed on by hand.
    override fun getStreamKeys(trackSelections: List<ExoTrackSelection>): List<StreamKey> = inner.getStreamKeys(trackSelections)
    @androidx.annotation.OptIn(androidx.media3.common.util.ExperimentalApi::class)
    override fun setUsesStreamPrerollFlags() = inner.setUsesStreamPrerollFlags()
    override fun setEndPositionUs(endPositionUs: Long): Long = inner.setEndPositionUs(endPositionUs)
}

/** The marker over the picture: at live, gone back (the same whether it is held here or comes from catch-up), or a past programme. */
enum class LiveBadge { LIVE, REWOUND, REPLAY }

fun liveBadge(replaying: Boolean, rewound: Boolean, lagMs: Long): LiveBadge = when {
    rewound -> LiveBadge.REWOUND
    replaying -> LiveBadge.REPLAY
    lagMs > 0 -> LiveBadge.REWOUND
    else -> LiveBadge.LIVE
}

/** "−30 s", "−2 min", "−6 h 5 min". */
fun behindLabel(ms: Long): String = if (ms < 59_500) "−${(ms + 500) / 1_000} s" else "−" + durationLabel(ms + 30_000)

/** What a press of rewind or forward does with local rewind on. */
sealed interface Skip {
    data object ToLive : Skip
    data object Stay : Skip
    /** Within what is held, to [backMs] behind live. */
    data class Held(val backMs: Long) : Skip
    /** Older than that: through the provider's catch-up. */
    data class CatchUp(val backMs: Long) : Skip
}

/** [deltaMs] negative = rewind. [local]: what is held now; [catchUp]: the channel has an archive. */
fun skipPlan(deltaMs: Long, local: LocalRewind, catchUp: Boolean): Skip {
    val back = local.lagMs - deltaMs
    return when {
        back < 2_000 -> if (deltaMs > 0) Skip.ToLive else Skip.Stay
        back <= local.keptMs -> Skip.Held(back)
        catchUp -> Skip.CatchUp(back)
        // Already at the oldest held: a press must not nudge it.
        local.backMs < 1_000 -> Skip.Stay
        else -> Skip.Held(local.keptMs)
    }
}

/** The rewind step in words, as in Settings: "30 s", "5 min". */
fun stepLabel(seconds: Int): String = if (seconds >= 60 && seconds % 60 == 0) "${seconds / 60} min" else "$seconds s"

/** The rewind step as written inside its button: "30s", "5m". */
fun stepInside(seconds: Int): String = if (seconds >= 60 && seconds % 60 == 0) "${seconds / 60}m" else "${seconds}s"
