package tv.receivarr.app.core.data

import tv.receivarr.app.core.model.Programme
import java.text.Collator

/** Every category the guide has and how many programmes carry it, the most common first (as the web lists them). */
fun categoryCounts(programmes: Sequence<Programme>): List<Pair<String, Int>> {
    val names = Collator.getInstance()
    return programmes.flatMap { it.categories }
        .map { it.trim() }.filter { it.isNotEmpty() }
        .groupBy { it.lowercase() }.values
        .map { it.first() to it.size }
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenComparator { a, b -> names.compare(a.first, b.first) })
}
