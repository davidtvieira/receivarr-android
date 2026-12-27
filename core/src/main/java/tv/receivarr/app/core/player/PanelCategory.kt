package tv.receivarr.app.core.player

import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.model.Channel

/** What the channel list shows: recent, favourite, or one group's channels. */
sealed interface PanelCategory {
    data object Recent : PanelCategory
    data object Favourites : PanelCategory
    data class Group(val id: String) : PanelCategory
}

/** The channels of this category, in the order it lists them. */
fun PanelCategory.channels(data: TvData, recents: List<String>, favourites: Set<String>): List<Channel> = when (this) {
    PanelCategory.Recent -> recents.mapNotNull(data::channel)
    PanelCategory.Favourites -> data.channels.filter { it.id in favourites }.sortedBy { it.num }
    is PanelCategory.Group -> data.channels.filter { it.groupId == id }
}
