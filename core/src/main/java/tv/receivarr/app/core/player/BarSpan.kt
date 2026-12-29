package tv.receivarr.app.core.player

import tv.receivarr.app.core.model.Programme

/** What the rewind bar covers, [start] to [end]; [low] is the furthest back it can be moved to. */
data class BarSpan(val start: Long, val end: Long, val low: Long, val programme: Boolean)

/**
 * With a guide: the programme, so live stands where it has got to. It can be moved back as far as there is something to
 * go back in: [windowMs] of catch-up, or without any what local rewind holds by now ([keptMs]). With no programme to measure
 * by, the time up to live, which is then at the far right: [liveWindowMs] of catch-up (how far back live can go), or the length
 * of local rewind ([wantMs]).
 */
fun barSpan(programme: Programme?, windowMs: Long, liveWindowMs: Long, wantMs: Long, keptMs: Long, position: Long, now: Long): BarSpan {
    if (programme != null) return BarSpan(programme.start, programme.end, maxOf(programme.start, now - if (windowMs > 0) windowMs else keptMs), true)
    if (windowMs <= 0) return BarSpan(now - maxOf(wantMs, keptMs), now, now - keptMs, false)
    val start = minOf(now - maxOf(liveWindowMs, wantMs), position)
    return BarSpan(start, now, start, false)
}
