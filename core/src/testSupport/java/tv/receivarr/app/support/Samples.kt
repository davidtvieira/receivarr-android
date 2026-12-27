package tv.receivarr.app.support

import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme

fun channel(
    id: String,
    name: String = "Channel $id",
    num: Int = id.toIntOrNull() ?: 0,
    archiveDays: Int = 0,
    group: String = "g",
    epg: String? = "epg$id",
) = Channel(id, name, num, archiveDays, group, icon = null, epgId = epg)

fun programme(start: Long, end: Long, title: String = "Programme", categories: List<String> = emptyList()) =
    Programme(start, end, title, categories = categories)
