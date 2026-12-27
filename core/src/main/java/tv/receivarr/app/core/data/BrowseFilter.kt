package tv.receivarr.app.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import tv.receivarr.app.core.model.Channel

/** Which channels Explore and the Guide show. Both pages share one filter. */
sealed interface ChannelFilter {
    data object All : ChannelFilter
    data object Favourites : ChannelFilter
    data class Group(val id: String) : ChannelFilter
}

/** The channels a filter keeps (the Guide's channel filter). */
fun ChannelFilter.matcher(favs: Set<String>): (Channel) -> Boolean = when (this) {
    ChannelFilter.All -> { _ -> true }
    ChannelFilter.Favourites -> { ch -> ch.id in favs }
    is ChannelFilter.Group -> { ch -> ch.groupId == id }
}

class BrowseFilter {
    private val _filter = MutableStateFlow<ChannelFilter>(ChannelFilter.All)
    val filter: StateFlow<ChannelFilter> = _filter.asStateFlow()

    fun set(f: ChannelFilter) = _filter.update { f }
}
