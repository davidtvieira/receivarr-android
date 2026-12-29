package tv.receivarr.app.core.player

import android.net.Uri
import android.util.SparseArray
import androidx.annotation.OptIn
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.ts.TsPayloadReader

/*
 * Hands H.264 pictures from a transport stream to the decoder whole.
 *
 * Most channels mark where each picture starts (an "access unit delimiter"). For those that don't,
 * Media3 can work it out from the pictures themselves (FLAG_DETECT_ACCESS_UNITS), but on a stream
 * that has the marks this also cuts off the mark, the headers and the captions as "pictures" of
 * their own. The decoder of a TV then gets about four pieces for each picture, falls behind in
 * scenes with a lot of movement, and the picture freezes while the sound plays on.
 * So each stream is looked at, and that way of reading is only for the ones without marks.
 */

/** Media3's extractors, with [WholePictureReaders] for transport streams. [tsFlags]: as for [DefaultTsPayloadReaderFactory]. */
@OptIn(UnstableApi::class)
class WholePictureExtractors(private val tsFlags: Int) : ExtractorsFactory {
    private val usual = DefaultExtractorsFactory().setTsExtractorFlags(tsFlags)

    override fun createExtractors(): Array<Extractor> = swap(usual.createExtractors())

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        swap(usual.createExtractors(uri, responseHeaders))

    private fun swap(list: Array<Extractor>): Array<Extractor> = Array(list.size) {
        if (list[it] !is TsExtractor) return@Array list[it]
        // As DefaultExtractorsFactory makes it, but for the readers.
        TsExtractor(
            TsExtractor.MODE_SINGLE_PMT, 0, DefaultSubtitleParserFactory(), TimestampAdjuster(0),
            WholePictureReaders(tsFlags), TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES,
        )
    }
}

@OptIn(UnstableApi::class)
private class WholePictureReaders(flags: Int) : TsPayloadReader.Factory {
    private val byMark = DefaultTsPayloadReaderFactory(flags and FLAG_DETECT_ACCESS_UNITS.inv())
    private val byPicture = DefaultTsPayloadReaderFactory(flags or FLAG_DETECT_ACCESS_UNITS)

    override fun createInitialPayloadReaders(): SparseArray<TsPayloadReader> = byMark.createInitialPayloadReaders()

    override fun createPayloadReader(streamType: Int, esInfo: TsPayloadReader.EsInfo): TsPayloadReader? {
        val marked = byMark.createPayloadReader(streamType, esInfo) ?: return null
        if (streamType != TsExtractor.TS_STREAM_TYPE_H264) return marked
        return H264PictureReader(marked, byPicture.createPayloadReader(streamType, esInfo) ?: return marked)
    }
}

/**
 * Gives the video to one of two readers, both writing to the same tracks: [marked] when the stream
 * has marks, else [unmarked]. It decides at the first packet, so nothing is held back, and
 * again if that changes: the server can go over to another source on the same connection.
 */
@OptIn(UnstableApi::class)
private class H264PictureReader(private val marked: TsPayloadReader, private val unmarked: TsPayloadReader) : TsPayloadReader {
    private var reader: TsPayloadReader? = null
    /** The last four bytes, as a mark can lie across two packets. */
    private var last = -1
    /** A mark was seen in the PES packet being read. */
    private var mark = false
    /** PES packets in a row without one. */
    private var without = 0

    override fun init(timestampAdjuster: TimestampAdjuster, extractorOutput: ExtractorOutput, idGenerator: TsPayloadReader.TrackIdGenerator) {
        val tracks = mutableListOf<TrackOutput>()
        marked.init(
            timestampAdjuster,
            object : ExtractorOutput by extractorOutput {
                override fun track(id: Int, type: Int) = extractorOutput.track(id, type).also { tracks += it }
            },
            idGenerator,
        )
        // The same tracks, in the same order.
        var next = 0
        unmarked.init(
            timestampAdjuster,
            object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput = tracks[next++]
                override fun endTracks() = Unit
                override fun seekMap(seekMap: SeekMap) = Unit
            },
            idGenerator,
        )
    }

    override fun seek() {
        marked.seek()
        unmarked.seek()
        reader = null
        last = -1
        mark = false
        without = 0
    }

    override fun consume(data: ParsableByteArray, flags: Int) {
        val starts = flags and TsPayloadReader.FLAG_PAYLOAD_UNIT_START_INDICATOR != 0
        if (starts) {
            without = if (mark) 0 else without + 1
            mark = false
            last = -1
        }
        look(data)
        if (starts) {
            val best = when {
                mark || without == 0 -> marked
                reader == null || without > PATIENCE -> unmarked
                else -> reader
            }
            if (best !== reader) {
                best?.seek()
                reader = best
            }
        }
        reader?.consume(data, flags) // none yet: the rest of a picture that began before we joined
    }

    /** Looks for 00 00 01 and a NAL unit of type 9. */
    private fun look(data: ParsableByteArray) {
        if (mark) return
        val bytes = data.data
        for (i in data.position until data.limit()) {
            last = (last shl 8) or (bytes[i].toInt() and 0xFF)
            if (last and MARK_BITS == MARK) {
                mark = true
                return
            }
        }
    }

    private companion object {
        const val MARK = 0x00000109
        /** All but the three bits that say how much a NAL unit matters. */
        const val MARK_BITS = 0x60.inv()
        /** This many PES packets without a mark (a second or so) before it counts as gone. */
        const val PATIENCE = 50
    }
}
