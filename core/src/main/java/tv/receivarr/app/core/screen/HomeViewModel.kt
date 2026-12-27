package tv.receivarr.app.core.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import tv.receivarr.app.core.util.DAY_MS
import tv.receivarr.app.core.util.ticker

/** What the big card shows. */
sealed interface Hero {
    data class Show(val airing: Airing) : Hero
    data class Welcome(val channelCount: Int) : Hero
}

data class HomeUi(
    val now: Long = System.currentTimeMillis(),
    val hero: Hero? = null,
    val onNow: List<Airing> = emptyList(),
    val comingUp: List<Airing> = emptyList(),
    val loading: Boolean = true,
)

class HomeViewModel(tv: TvRepository, user: UserRepository) : ViewModel() {

    val ui: StateFlow<HomeUi> = combine(tv.data, user.data, ticker()) { data, u, now -> build(data, u, now) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUi())

    private fun build(data: TvData, u: UserData, now: Long): HomeUi {
        if (data.isEmpty) return HomeUi(now = now, loading = true)
        val favs = u.profile.favs.toSet()
        // In the order the viewer put them: the first matters most.
        val favCatOrder = u.profile.favCats.map { it.lowercase() }.distinct()
        val favCats = favCatOrder.toSet()
        /** The viewer's highest-placed category this programme has (or after all of them). */
        fun rank(a: Airing): Int = a.programme.categories
            .map { favCatOrder.indexOf(it.lowercase()) }.filter { it >= 0 }.minOrNull() ?: favCatOrder.size

        val onNow = data.channels.mapNotNull { ch ->
            data.onNow(ch, now)?.takeUnless { it.isOffAir }?.let { Airing(ch, it) }
        }

        // Both rows: favourite categories first (on favourite channels, then on any channel; within
        // each, programmes with only favourite categories before those that also have others), then
        // the rest of the favourite channels, then everything else. Within a group, channel-list
        // order (A seguir: soonest first).
        fun tier(a: Airing): Int {
            val cats = a.programme.categories.map { it.lowercase() }
            val matches = cats.count { it in favCats }
            val fav = a.channel.id in favs
            if (matches == 0) return if (fav) 4 else 5
            val pure = matches == cats.size
            return (if (fav) 0 else 2) + (if (pure) 0 else 1)
        }

        // By category order first (the viewer's first category leads), then the tiers within it.
        val ranked = onNow.sortedWith(compareBy<Airing>(::rank).thenBy(::tier).thenBy { it.channel.num }).take(50)
        val hero = ranked.firstOrNull()?.let(Hero::Show) ?: lastWatched(data, u) ?: Hero.Welcome(data.channels.size)

        val comingUp = data.channels
            .flatMap { ch ->
                data.programmes(ch)
                    .filter { it.start in (now + 1)..(now + DAY_MS) && !it.isOffAir }
                    .map { Airing(ch, it) }
            }
            .sortedWith(compareBy<Airing>(::rank).thenBy(::tier).thenBy { it.programme.start }.thenBy { it.channel.num })
            .take(50)

        return HomeUi(now, hero, ranked, comingUp, loading = false)
    }

    /** Nothing on now: the programme last watched, if the guide still has it. */
    private fun lastWatched(data: TvData, u: UserData): Hero? {
        val last = u.lastWatched ?: return null
        val ch = data.channel(last.channelId) ?: return null
        val p = data.programmes(ch).firstOrNull { it.start == last.programmeStart } ?: return null
        return Hero.Show(Airing(ch, p))
    }
}
