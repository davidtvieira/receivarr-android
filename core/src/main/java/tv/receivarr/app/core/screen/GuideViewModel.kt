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
import tv.receivarr.app.core.data.BrowseFilter
import tv.receivarr.app.core.data.ChannelFilter
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.data.TvRepository
import tv.receivarr.app.core.data.UserData
import tv.receivarr.app.core.data.UserRepository
import tv.receivarr.app.core.data.matcher
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Group
import tv.receivarr.app.core.util.fold

data class GuideUi(
    val data: TvData = TvData(),
    /** The rows, in channel-number order, after the filter and the search. */
    val channels: List<Channel> = emptyList(),
    val total: Int = 0,
    val favourites: Set<String> = emptySet(),
    val groups: List<Group> = emptyList(),
    val filter: ChannelFilter = ChannelFilter.All,
    /** Programmes matching the search, as "channelId@start"; empty without a search. */
    val matches: Set<String> = emptySet(),
    val query: String = "",
)

/** A programme the search found, and its row. */
data class GuideMatch(val row: Int, val key: String, val start: Long)

/** Every match still to end after [now], row by row as shown: what the previous and next buttons step through. */
fun GuideUi.found(now: Long): List<GuideMatch> =
    if (matches.isEmpty()) emptyList()
    else channels.flatMapIndexed { row, ch ->
        data.programmes(ch).filter { it.end > now }.map { GuideMatch(row, GuideViewModel.key(ch, it.start), it.start) }.filter { it.key in matches }
    }

/** The Guide's rows: the shared Explore filter, then the search over names and programme titles. */
@OptIn(FlowPreview::class)
class GuideViewModel(
    tv: TvRepository,
    private val user: UserRepository,
    private val browse: BrowseFilter,
) : ViewModel() {

    val query = MutableStateFlow("")

    val ui: StateFlow<GuideUi> = combine(tv.data, user.data, browse.filter, query.debounce(350), ::build)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GuideUi())

    fun select(f: ChannelFilter) = browse.set(f)

    private fun build(data: TvData, u: UserData, chosen: ChannelFilter, q: String): GuideUi {
        // Every channel, the favourites or one group, by number.
        val filter = chosen
        val favs = u.profile.favs.toSet()
        val now = System.currentTimeMillis()
        var rows = data.channels.filter(filter.matcher(favs)).sortedBy { it.num }
        val total = rows.size
        val matches = mutableSetOf<String>()
        val needle = q.trim().fold()
        if (needle.isNotEmpty()) {
            rows = rows.filter { ch ->
                var hit = false
                data.programmes(ch).forEach { p -> if (needle in p.title.fold()) { matches += key(ch, p.start); hit = true } }
                hit || needle in ch.name.fold()
            }
        }
        return GuideUi(data, rows.take(MAX_ROWS), total, favs, data.groups, filter, matches, q)
    }

    companion object {
        const val MAX_ROWS = 300
        fun key(ch: Channel, start: Long) = "${ch.id}@$start"
    }
}
