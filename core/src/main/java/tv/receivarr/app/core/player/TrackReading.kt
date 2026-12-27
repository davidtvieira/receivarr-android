package tv.receivarr.app.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import tv.receivarr.app.core.model.StreamInfo

/** The audio and subtitle tracks the viewer can pick from. */
@OptIn(UnstableApi::class)
internal fun Tracks.choices(): TrackChoices {
    fun of(type: Int) = groups.filter { it.type == type && it.isSupported }.flatMap { g ->
        (0 until g.length).filter { g.isTrackSupported(it) }.map { i ->
            val f = g.getTrackFormat(i)
            TrackOption(type, g.mediaTrackGroup, i, f.language?.takeUnless { it == "und" }, f.label, f.channelCount, g.isTrackSelected(i))
        }
    }
    return TrackChoices(of(C.TRACK_TYPE_AUDIO), of(C.TRACK_TYPE_TEXT))
}

/** What is being decoded right now; null before there is any picture or sound. */
@OptIn(UnstableApi::class)
internal fun Tracks.decoded(): StreamInfo? {
    fun selected(type: Int) = groups.filter { it.type == type }.flatMap { g ->
        (0 until g.length).filter { g.isTrackSelected(it) }.map { g.getTrackFormat(it) }
    }.firstOrNull()
    val v = selected(C.TRACK_TYPE_VIDEO)
    val a = selected(C.TRACK_TYPE_AUDIO)
    if (v == null && a == null) return null
    return StreamInfo(
        width = v?.width?.coerceAtLeast(0) ?: 0, height = v?.height?.coerceAtLeast(0) ?: 0,
        fps = v?.frameRate?.takeIf { it > 0 }?.toDouble() ?: 0.0,
        video = v?.sampleMimeType?.substringAfter('/').orEmpty(),
        audio = a?.sampleMimeType?.substringAfter('/').orEmpty(),
        channels = a?.channelCount?.takeIf { it > 0 }?.toString().orEmpty(),
        kbps = ((v?.bitrate ?: -1).coerceAtLeast(0) + (a?.bitrate ?: -1).coerceAtLeast(0)) / 1000,
    )
}
