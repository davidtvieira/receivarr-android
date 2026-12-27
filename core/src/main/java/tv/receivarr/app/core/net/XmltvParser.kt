package tv.receivarr.app.core.net

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import tv.receivarr.app.core.model.Programme
import java.io.InputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/**
 * Streams an XMLTV document into programmes grouped by guide channel id.
 * The whole guide can be tens of MB, so it is read with a pull parser and
 * anything outside [window] is dropped as it goes.
 */
object XmltvParser {

    private val TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z")

    fun parse(input: InputStream, window: LongRange): Map<String, List<Programme>> {
        val out = HashMap<String, MutableList<Programme>>()
        val p = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(input, null)
        }
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && p.name == "programme") {
                val channel = p.getAttributeValue(null, "channel") ?: continue
                val start = parseTime(p.getAttributeValue(null, "start"))
                val stop = parseTime(p.getAttributeValue(null, "stop"))
                val prog = readProgramme(p, start, stop) ?: continue
                if (prog.end > window.first && prog.start < window.last) {
                    out.getOrPut(channel) { ArrayList() }.add(prog)
                }
            }
        }
        out.values.forEach { list -> list.sortBy { it.start } }
        return out
    }

    /** Reads the children of one <programme>; the parser ends on its END_TAG. */
    private fun readProgramme(p: XmlPullParser, start: Long?, stop: Long?): Programme? {
        var title = ""
        var desc = ""
        var episode: String? = null
        var image: String? = null
        val cats = LinkedHashSet<String>()
        val depth = p.depth
        while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
            if (p.eventType != XmlPullParser.START_TAG) continue
            when (p.name) {
                "title" -> title = p.nextText().trim()
                "desc" -> desc = p.nextText().trim()
                "category" -> p.nextText().trim().takeIf { it.isNotEmpty() }?.let(cats::add)
                "episode-num" -> episode = p.nextText().trim().ifEmpty { null }
                "icon" -> if (image == null) image = p.getAttributeValue(null, "src")?.trim()?.ifEmpty { null }
            }
        }
        if (start == null || stop == null || stop <= start) return null
        return Programme(start, stop, title, desc, cats.toList(), episode, image)
    }

    /** "20261127094500 +0000" → epoch ms. A missing offset means UTC. */
    fun parseTime(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        val t = s.trim().let { if (it.length == 14) "$it +0000" else it }
        return runCatching { OffsetDateTime.parse(t, TIME).toInstant().toEpochMilli() }.getOrNull()
    }
}
