package tv.receivarr.app.core.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tv.receivarr.app.core.data.DeviceSettings
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.data.TvRepository
import tv.receivarr.app.core.data.UserData
import tv.receivarr.app.core.data.UserRepository
import tv.receivarr.app.core.data.isOffAir
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.util.fold

data class SearchUi(
    val query: String = "",
    val favouritesOnly: Boolean = false,
    val now: Long = System.currentTimeMillis(),
    /** Channels whose name matches. */
    val channels: List<Channel> = emptyList(),
    val onNow: List<Airing> = emptyList(),
    val comingUp: List<Airing> = emptyList(),
    /** Ended programmes that can still be replayed (catch-up). */
    val earlier: List<Airing> = emptyList(),
    val favourites: Set<String> = emptySet(),
) {
    val nothingFound get() = query.isNotBlank() && channels.isEmpty() && onNow.isEmpty() && comingUp.isEmpty() && earlier.isEmpty()
}

/** Search over channel names and every programme in the guide (accents and case ignored). */
@OptIn(FlowPreview::class)
class SearchViewModel(
    tv: TvRepository,
    private val user: UserRepository,
    private val settings: DeviceSettings,
    catchup: Boolean,
) : ViewModel() {

    val query = MutableStateFlow("")
    val favouritesOnly = MutableStateFlow(false)

    val ui: StateFlow<SearchUi> = combine(query.debounce(250), favouritesOnly, tv.data, user.data) { q, fav, data, u ->
        build(q.trim(), fav, data, u, catchup)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUi())

    val recentSearches: StateFlow<List<String>> = settings.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Keeps the current query in the recent searches (on Search, or when a result is opened). */
    fun rememberQuery() {
        val q = query.value.trim()
        if (q.isNotEmpty()) viewModelScope.launch { settings.addSearch(q) }
    }

    private fun build(q: String, favOnly: Boolean, data: TvData, u: UserData, catchup: Boolean): SearchUi {
        val now = System.currentTimeMillis()
        val favs = u.profile.favs.toSet()
        val pool = data.channels.filter { !favOnly || it.id in favs }
        if (q.isEmpty()) return SearchUi(q, favOnly, now, favourites = favs)
        val needle = q.fold()
        val onNow = mutableListOf<Airing>()
        val coming = mutableListOf<Airing>()
        val earlier = mutableListOf<Airing>()
        for (ch in pool) {
            for (p in data.programmes(ch)) {
                if (p.isOffAir || needle !in p.title.fold()) continue
                when {
                    p.isLive(now) -> onNow += Airing(ch, p)
                    p.start > now -> coming += Airing(ch, p)
                    catchup && ch.canReplay(p, now) -> earlier += Airing(ch, p)
                }
            }
        }
        return SearchUi(
            query = q,
            favouritesOnly = favOnly,
            now = now,
            channels = pool.filter { needle in it.name.fold() }.take(LIMIT),
            onNow = onNow.take(LIMIT),
            comingUp = coming.sortedBy { it.programme.start }.take(LIMIT),
            earlier = earlier.sortedByDescending { it.programme.start }.take(LIMIT),
            favourites = favs,
        )
    }

    companion object {
        private const val LIMIT = 40

    }
}
