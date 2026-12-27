package tv.receivarr.app.core.player

import android.util.Log
import tv.receivarr.core.BuildConfig
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The stream's frame rate, read by the player itself from the times of the frames as they arrive,
 * before the decoder (which may stamp them unevenly). Live TS often states no rate. 0 until
 * enough frames have gone by.
 */
class FrameRateMeter {
    private val _fps = MutableStateFlow(0.0)
    val fps: StateFlow<Double> = _fps.asStateFlow()

    private val times = LongArray(SAMPLES)
    private var count = 0

    /** A new stream: forget the old one's rate. */
    @Synchronized
    fun reset() {
        count = 0
        _fps.value = 0.0
    }

    /** On the playback thread, once per frame read, in decoding order (not quite the order shown). */
    @Synchronized
    fun add(timeUs: Long) {
        times[count++] = timeUs
        if (count < SAMPLES) return
        count = 0
        val sorted = times.sortedArray()
        val gaps = LongArray(SAMPLES - 1) { sorted[it + 1] - sorted[it] }.filter { it > 0 }
        if (gaps.isEmpty()) return
        // Holes in the stream (and the frames out of order across the window's ends) are left out.
        val median = gaps.sorted()[gaps.size / 2]
        val measured = 1_000_000.0 / gaps.filter { it <= median * 3 / 2 }.average()
        val standard = RATES.minBy { abs(it - measured) }
        val match = abs(standard - measured) / standard < 0.02
        if (match && standard != _fps.value) {
            if (BuildConfig.DEBUG) Log.i("FrameRate", "stream %.2f fps -> %.2f".format(measured, standard))
            _fps.value = standard
        }
    }

    private companion object {
        const val SAMPLES = 100
        val RATES = listOf(24000.0 / 1001, 24.0, 25.0, 30000.0 / 1001, 30.0, 50.0, 60000.0 / 1001, 60.0)
    }
}
