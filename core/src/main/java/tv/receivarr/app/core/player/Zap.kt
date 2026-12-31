package tv.receivarr.app.core.player

import tv.receivarr.app.core.model.Channel

/** From the channel [from], [by] places on through [order] and round its ends, to the first one that [may] be opened; null: there is no other. */
internal fun nextInOrder(order: List<Channel>, from: String?, by: Int, may: (Channel) -> Boolean): Channel? {
    val at = order.indexOfFirst { it.id == from }.coerceAtLeast(0)
    return (1 until order.size).map { order[(at + it * by).mod(order.size)] }.firstOrNull(may)
}
