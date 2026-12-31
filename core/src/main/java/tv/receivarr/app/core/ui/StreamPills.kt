package tv.receivarr.app.core.ui

import tv.receivarr.app.core.model.StreamInfo
import java.util.Locale

/** "1080p", "25 fps", "H.264", "AAC stereo", "4.4 Mbps": whatever is known. */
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
        listOfNotNull(a.removePrefix("MP4A-LATM").ifEmpty { "AAC" }.let { NAMES[it] ?: it }, layout).joinToString(" ")
    }
    return listOfNotNull(
        i.height.takeIf { it > 0 }?.let { "${it}p" },
        i.fps.takeIf { it > 0 }?.let { "${Math.round(it)} fps" },
        i.video.uppercase().takeIf { it.isNotBlank() }?.let { NAMES[it] ?: it },
        audio,
        i.kbps.takeIf { it > 0 }?.let { String.format(Locale.ROOT, "%.1f Mbps", it / 1000.0) },
    )
}

/** As the web player writes them. */
private val NAMES = mapOf(
    "AVC" to "H.264", "H264" to "H.264", "HEVC" to "H.265", "H265" to "H.265", "MPEG2VIDEO" to "MPEG-2", "MPEG2" to "MPEG-2",
    "AC3" to "AC-3", "EAC3" to "E-AC-3",
)
