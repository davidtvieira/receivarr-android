package tv.receivarr.app.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Group
import tv.receivarr.app.core.model.Programme

/** Channels, groups and the guide, as last loaded. Also the on-disk cache format. */
@Serializable
data class TvData(
    val channels: List<Channel> = emptyList(),
    val groups: List<Group> = emptyList(),
    /** Programmes by XMLTV channel id, sorted by start. */
    val guide: Map<String, List<Programme>> = emptyMap(),
    val channelsLoadedAt: Long = 0,
    val guideLoadedAt: Long = 0,
    /** The server this came from. */
    val from: String = "",
) {
    val isEmpty get() = channels.isEmpty()

    fun programmes(ch: Channel): List<Programme> = ch.epgId?.let { guide[it] }.orEmpty()

    fun onNow(ch: Channel, now: Long): Programme? = programmes(ch).let { list ->
        val i = indexAt(list, now)
        list.getOrNull(i)?.takeIf { it.isLive(now) }
    }

    fun next(ch: Channel, now: Long): Programme? =
        programmes(ch).firstOrNull { it.start >= now }

    fun channel(id: String): Channel? = byId[id]

    @Transient
    private val byId: Map<String, Channel> = channels.associateBy { it.id }

    /** Index of the last programme starting at or before [t] (binary search). */
    private fun indexAt(list: List<Programme>, t: Long): Int {
        var lo = 0
        var hi = list.size - 1
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (list[mid].start <= t) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }
}

/** Placeholder slots some guides use for "nothing on" (never on Home or in Search, still in the Guide). The same list as the web's. */
private val OFF_AIR = Regex(
    """(sem\s+emiss[ãa]o|fim\s+de\s+emiss[ãa]o|sem\s+programa[çc][ãa]o|sem\s+informa[çc][ãa]o|em\s+breve|""" +
        """no\s+(broadcast|programme|program|information|info)|off[\s-]*air|close\s*down|end\s+of\s+(transmission|broadcast)|""" +
        """to\s+be\s+announced|tba|tbc)\s*\.?""",
    RegexOption.IGNORE_CASE,
)

val Programme.isOffAir get() = OFF_AIR.matches(title.trim())
