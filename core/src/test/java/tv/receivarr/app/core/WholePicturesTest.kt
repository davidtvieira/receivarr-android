package tv.receivarr.app.core

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
import androidx.media3.extractor.ts.TsExtractor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tv.receivarr.app.core.player.WholePictureExtractors

private const val FLAGS = FLAG_ALLOW_NON_IDR_KEYFRAMES

/** Keeps what the decoder would be given. */
@OptIn(UnstableApi::class)
private class Video : TrackOutput {
    private val bytes = ByteArrayOutputStream()
    val pieces = mutableListOf<ByteArray>()
    var format: Format? = null

    override fun format(format: Format) { this.format = format }

    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
        val b = ByteArray(length)
        return input.read(b, 0, length).also { if (it > 0) bytes.write(b, 0, it) }
    }

    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
        val b = ByteArray(length)
        data.readBytes(b, 0, length)
        bytes.write(b)
    }

    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
        val end = bytes.size() - offset
        pieces += bytes.toByteArray().copyOfRange(end - size, end)
    }
}

/** Where a NAL unit of one of [types] starts in here (its type byte). */
private fun ByteArray.nals(vararg types: Int): List<Int> =
    (3 until size).filter { this[it - 3].toInt() == 0 && this[it - 2].toInt() == 0 && this[it - 1].toInt() == 1 && (this[it].toInt() and 0x1F) in types }

private fun ByteArray.hasPicture() = nals(1, 5).isNotEmpty()

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WholePicturesTest {
    /** The first seconds of the test channel, which marks its pictures. */
    private val marked = javaClass.getResourceAsStream("/live.ts")!!.readBytes().copyOf(188 * 800)

    /** [ts] with the marks from byte [from] on turned into a type of NAL unit that says nothing. */
    private fun withoutMarks(ts: ByteArray, from: Int = 0) = ts.copyOf().also { b -> ts.nals(9).filter { it >= from }.forEach { b[it] = 24 } }

    private fun read(ts: ByteArray, factory: ExtractorsFactory = WholePictureExtractors(FLAGS)): Video {
        val video = Video()
        val extractor = factory.createExtractors().single { it is TsExtractor }
        extractor.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = if (type == C.TRACK_TYPE_VIDEO) video else Video()
            override fun endTracks() = Unit
            override fun seekMap(seekMap: SeekMap) = Unit
        })
        val stream = ByteArrayInputStream(ts)
        val input = DefaultExtractorInput({ b, offset, length -> stream.read(b, offset, length) }, 0, C.LENGTH_UNSET.toLong()) // live: no length
        do {
            val result = extractor.read(input, PositionHolder())
            check(result != Extractor.RESULT_SEEK)
        } while (result != Extractor.RESULT_END_OF_INPUT)
        return video
    }

    @Test(timeout = 20_000) fun `a channel with marks gives one piece for each picture`() {
        val pictures = marked.nals(9).size
        assertTrue("$pictures pictures", pictures > 20)
        val video = read(marked)
        assertTrue(video.format != null)
        assertTrue("${video.pieces.size} pieces of $pictures pictures", video.pieces.size in pictures - 2..pictures)
        assertTrue(video.pieces.all { it.hasPicture() })
    }

    @Test(timeout = 20_000) fun `finding the pictures without the marks would cut them up`() {
        val cut = read(marked, DefaultExtractorsFactory().setTsExtractorFlags(FLAGS or FLAG_DETECT_ACCESS_UNITS))
        assertTrue(cut.pieces.any { !it.hasPicture() })
    }

    @Test(timeout = 20_000) fun `a channel without marks still has a picture`() {
        val pictures = marked.nals(9).size
        // Media3 alone shows nothing.
        assertEquals(0, read(withoutMarks(marked), DefaultExtractorsFactory().setTsExtractorFlags(FLAGS)).pieces.size)
        val video = read(withoutMarks(marked))
        assertTrue(video.format != null)
        assertTrue(video.pieces.count { it.hasPicture() } >= pictures - 3)
    }

    @Test(timeout = 20_000) fun `it follows a change of source on the same connection`() {
        val pictures = marked.nals(9).size
        // Marks begin: whole pictures, from the next keyframe on.
        val later = read(withoutMarks(marked) + marked + marked).pieces.takeLast(pictures - 3)
        assertEquals(0, later.count { !it.hasPicture() })
        // They stop: after a moment without a picture it goes on.
        val gone = read(withoutMarks(marked + marked + marked, from = marked.size))
        assertTrue(gone.pieces.count { it.hasPicture() } > pictures * 3 / 2)
    }
}
