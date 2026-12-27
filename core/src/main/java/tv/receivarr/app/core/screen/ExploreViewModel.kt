package tv.receivarr.app.core.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.text.Collator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.data.TvRepository
import tv.receivarr.app.core.data.UserData
import tv.receivarr.app.core.data.UserRepository
import tv.receivarr.app.core.data.isOffAir
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.util.HOUR_MS
import tv.receivarr.app.core.util.ticker

/** One row of programmes: a fixed kind (title from resources) or a category / group by name. */
data class ExploreRow(val key: String, val kind: Kind, val name: String, val items: List<Airing>, val favourite: Boolean = false) {
    enum class Kind { CATEGORY, GROUP }
}

data class ExploreUi(
    val now: Long = System.currentTimeMillis(),
    val rows: List<ExploreRow> = emptyList(),
    val loading: Boolean = true,
)

/**
 * Explore: programmes across every channel, by what they are rather than where they are (the
 * Guide is by channel and time). Rows: one per EPG category (favourite categories first, then the biggest), each on
 * now first then the next three hours. No categories in the guide: one row per channel group.
 */
class ExploreViewModel(tv: TvRepository, user: UserRepository) : ViewModel() {

    val ui: StateFlow<ExploreUi> = combine(tv.data, user.data, ticker(), ::build)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExploreUi())

    private fun build(data: TvData, u: UserData, now: Long): ExploreUi {
        if (data.isEmpty) return ExploreUi(now = now)
        val favs = u.profile.favs.toSet()
        val favCats = u.profile.favCats.map { it.lowercase() }
        val collator = Collator.getInstance()
        // Favourite channels first, then channel order.
        val order = compareBy<Airing>({ it.channel.id !in favs }, { it.channel.num })

        val window = data.channels.flatMap { ch ->
            data.programmes(ch)
                .filter { !it.isOffAir && it.end > now && it.start < now + WINDOW }
                .map { Airing(ch, it) }
        }
        val live = window.filter { it.programme.isLive(now) }

        val rows = mutableListOf<ExploreRow>()
        // Categories as the guide spells them, grouped case-insensitively.
        val byCat = LinkedHashMap<String, MutableList<Airing>>()
        val names = HashMap<String, String>()
        window.forEach { a ->
            a.programme.categories.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.forEach { cat ->
                val k = cat.lowercase()
                names.putIfAbsent(k, cat)
                byCat.getOrPut(k) { mutableListOf() } += a
            }
        }
        // The viewer's categories first (in the order picked), then every other A to Z; the
        // screen shows them 10 at a time, more as it scrolls down.
        val catRows = byCat.entries
            .sortedWith(
                compareBy<Map.Entry<String, MutableList<Airing>>> { favCats.indexOf(it.key).let { i -> if (i < 0) Int.MAX_VALUE else i } }
                    .then(compareBy(collator) { names.getValue(it.key) }),
            )
            .map { (k, list) ->
                val items = list.sortedWith(compareBy<Airing> { !it.programme.isLive(now) }.thenBy { if (it.programme.isLive(now)) 0 else it.programme.start }.then(order)).take(MAX)
                ExploreRow("cat:$k", ExploreRow.Kind.CATEGORY, names.getValue(k), items, favourite = k in favCats)
            }
        if (catRows.isNotEmpty()) rows += catRows
        else data.groups.forEach { g ->
            // No categories in this guide: what's on now, by channel group.
            live.filter { it.channel.groupId == g.id }.sortedWith(order).take(MAX)
                .takeIf { it.isNotEmpty() }
                ?.let { rows += ExploreRow("group:${g.id}", ExploreRow.Kind.GROUP, g.name, it) }
        }
        return ExploreUi(now, rows, loading = false)
    }

    private companion object {
        const val WINDOW = 3 * HOUR_MS
        const val MAX = 30
    }
}
