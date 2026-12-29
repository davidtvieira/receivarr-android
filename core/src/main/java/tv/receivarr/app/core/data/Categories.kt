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

/**
 * Which of the [picked] categories the guide has nothing of now: shown grey, and removed only when the viewer
 * asks in Settings, as they can come back (a sport out of season, a provider that renames). None while the guide has no categories at all to compare with.
 */
fun missingCategories(picked: List<String>, guide: List<String>): Set<String> {
    if (guide.isEmpty()) return emptySet()
    val there = guide.mapTo(HashSet()) { it.trim().lowercase() }
    return picked.filterTo(LinkedHashSet()) { it.trim().lowercase() !in there }
}
