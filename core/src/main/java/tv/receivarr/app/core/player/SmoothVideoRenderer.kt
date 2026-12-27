package tv.receivarr.app.core.player

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * The usual video renderer, with the frames' times spaced evenly first. Some TV decoders hand
 * back 50 fps interlaced pictures stamped 16.7, 16.7, 16.7, 16.7, 33.4 ms apart: shown as
 * stamped they stutter, and on a 50 Hz screen every fifth frame misses its slot.
 */
@OptIn(UnstableApi::class)
class SmoothVideoRenderer(
    builder: MediaCodecVideoRenderer.Builder,
    /** Told each frame's time as it comes from the stream. */
    private val meter: FrameRateMeter,
) : MediaCodecVideoRenderer(builder) {
    private val pacer = FramePacer()

    override fun onPositionReset(positionUs: Long, joining: Boolean, sampleStreamIsResetToKeyFrame: Boolean) {
        pacer.reset()
        super.onPositionReset(positionUs, joining, sampleStreamIsResetToKeyFrame)
    }

    override fun onQueueInputBuffer(buffer: DecoderInputBuffer) {
        meter.add(buffer.timeUs)
        super.onQueueInputBuffer(buffer)
    }

    override fun processOutputBuffer(
        positionUs: Long,
        elapsedRealtimeUs: Long,
        codec: MediaCodecAdapter?,
        buffer: ByteBuffer?,
        bufferIndex: Int,
        bufferFlags: Int,
        sampleCount: Int,
        bufferPresentationTimeUs: Long,
        isDecodeOnlyBuffer: Boolean,
        isLastBuffer: Boolean,
        format: Format,
    ): Boolean = super.processOutputBuffer(
        positionUs, elapsedRealtimeUs, codec, buffer, bufferIndex, bufferFlags, sampleCount,
        pacer.time(bufferPresentationTimeUs), isDecodeOnlyBuffer, isLastBuffer, format,
    )
}

/**
 * Evens out frame times: each one an average frame after the last, leaning gently towards the
 * decoder's own time so they never drift apart. Times that are already even pass unchanged.
 */
class FramePacer {
    private val gaps = LongArray(WINDOW)
    private var count = 0
    private var raw = Long.MIN_VALUE
    private var paced = 0L

    fun reset() {
        count = 0
        raw = Long.MIN_VALUE
    }

    /** The time to show the frame stamped [us]. Asked again for the same frame, the same answer. */
    fun time(us: Long): Long {
        if (us == raw) return paced
        val gap = us - raw
        if (raw == Long.MIN_VALUE || gap <= 0 || gap > MAX_GAP_US) {
            count = 0
            raw = us
            paced = us
            return us
        }
        raw = us
        gaps[count++ % WINDOW] = gap
        val n = minOf(count, WINDOW)
        var sum = 0L
        var min = Long.MAX_VALUE
        var max = 0L
        for (i in 0 until n) {
            sum += gaps[i]
            min = minOf(min, gaps[i])
            max = maxOf(max, gaps[i])
        }
        if (n < MIN_SAMPLES || max - min <= EVEN_US) {
            paced = us
            return us
        }
        val next = paced + sum / n
        val off = us - next
        paced = if (abs(off) > MAX_OFF_US) us else next + off / 20
        return paced
    }

    private companion object {
        const val WINDOW = 100
        const val MIN_SAMPLES = 25
        const val EVEN_US = 4_000L
        const val MAX_OFF_US = 50_000L
        const val MAX_GAP_US = 200_000L
    }
}
