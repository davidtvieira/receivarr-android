package tv.receivarr.app.core.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint

/*
 * Lets the player jump ahead inside what it has already downloaded of a live stream. Media3 only
 * seeks within the buffer of a stream that says it can be sought and has a length; a live one has
 * neither, and any seek reopens it. So a live stream is described as seekable and a day long.
 * Only ever seek to a position that is already buffered.
 */

private const val DAY_US = 24 * 3_600_000_000L

@OptIn(UnstableApi::class)
private object BufferOnlySeekMap : SeekMap {
    override fun isSeekable() = true
    override fun getDurationUs() = DAY_US
    override fun getSeekPoints(timeUs: Long) = SeekMap.SeekPoints(SeekPoint(timeUs, 0))
}

@OptIn(UnstableApi::class)
private class SkippableExtractor(private val inner: Extractor) : Extractor by inner {
    override fun init(output: ExtractorOutput) = inner.init(object : ExtractorOutput by output {
        override fun seekMap(seekMap: SeekMap) {
            val live = !seekMap.isSeekable && seekMap.durationUs == C.TIME_UNSET
            output.seekMap(if (live) BufferOnlySeekMap else seekMap)
        }
    })
}

@OptIn(UnstableApi::class)
class SkippableExtractors(private val inner: ExtractorsFactory) : ExtractorsFactory {
    override fun createExtractors(): Array<Extractor> = wrap(inner.createExtractors())

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        wrap(inner.createExtractors(uri, responseHeaders))

    private fun wrap(list: Array<Extractor>): Array<Extractor> = Array(list.size) { SkippableExtractor(list[it]) }
}

/**
 * A live stream is always reopened from "now": with a length set (above), the player's own retry
 * would otherwise ask for the byte it had reached.
 */
@OptIn(UnstableApi::class)
class FromNowDataSource(private val inner: DataSource) : DataSource by inner {
    override fun open(dataSpec: DataSpec): Long = inner.open(dataSpec.buildUpon().setPosition(0).build())
}
