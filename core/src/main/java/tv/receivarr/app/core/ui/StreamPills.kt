package tv.receivarr.app.core.ui

import tv.receivarr.app.core.model.StreamInfo
import java.util.Locale

/** "1080p", "25 fps", "H264", "AAC stereo", "4.4 Mbps": whatever is known. */
fun streamPills(i: StreamInfo?): List<String> {
    if (i == null) return emptyList()
    val audio = i.audio.uppercase().takeIf { it.isNotBlank() }?.let { a ->
        val layout = when (i.channels.lowercase()) {
            "1", "mono" -> "mono"
            "2", "stereo" -> "stereo"
            "6", "5.1", "5.1(side)" -> "5.1"
            "8", "7.1" -> "7.1"
            else -> null
        }
        listOfNotNull(a.removePrefix("MP4A-LATM").ifEmpty { "AAC" }, layout).joinToString(" ")
    }
    return listOfNotNull(
        i.height.takeIf { it > 0 }?.let { "${it}p" },
        i.fps.takeIf { it > 0 }?.let { "${Math.round(it)} fps" },
        i.video.uppercase().replace("AVC", "H264").replace("HEVC", "H265").takeIf { it.isNotBlank() },
        audio,
        i.kbps.takeIf { it > 0 }?.let { String.format(Locale.ROOT, "%.1f Mbps", it / 1000.0) },
    )
}
