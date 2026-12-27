package tv.receivarr.app.core.data

import tv.receivarr.app.core.model.Programme

/**
 * A new guide laid over the one there was, so nothing is lost: each channel takes the new
 * programmes, keeps the earlier ones the new guide no longer lists (back to [from]), and keeps
 * everything when the new guide has nothing for it.
 */
fun mergeGuide(old: Map<String, List<Programme>>, new: Map<String, List<Programme>>, from: Long): Map<String, List<Programme>> =
    (old.keys + new.keys).associateWith { id ->
        val fresh = new[id].orEmpty()
        val start = fresh.minOfOrNull { it.start } ?: Long.MAX_VALUE
        old[id].orEmpty().filter { it.end > from && it.end <= start } + fresh
    }.filterValues { it.isNotEmpty() }

/**
 * Lists on screen are keyed by channel, and by channel and start time, so a repeat of either
 * crashes them. Some guides list two programmes at one time (two sources for one channel): the
 * longer one stays. [programmes] must be sorted by start.
 */
fun oncePerStart(programmes: List<Programme>): List<Programme> {
    if ((1 until programmes.size).none { programmes[it].start == programmes[it - 1].start }) return programmes
    return programmes.groupBy { it.start }.values.map { same -> same.maxBy { it.end } }
}

fun TvData.withoutRepeats(): TvData = copy(
    channels = channels.distinctBy { it.id },
    guide = guide.mapValues { oncePerStart(it.value) },
)
