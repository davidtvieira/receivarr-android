package tv.receivarr.app.ui.guide

import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme

/**
 * The Guide's position: which part of the timeline is on screen and what has the
 * remote's focus. Moves by time, not by geometry (see the Remote table in the TV README):
 * Left/Right step through one channel's programmes, Up/Down keep [focusTime].
 */
data class GuideCursor(
    /** Left edge of the visible timeline. */
    val viewStart: Long,
    /** Focused row in the filtered channel list. */
    val row: Int = 0,
    /** Start of the focused programme; null = the channel name cell. */
    val programmeStart: Long? = null,
    /** The time Up/Down look for in the next row. */
    val focusTime: Long = viewStart,
)

/** Pure navigation over [channels]' programmes; [span] is the visible duration. */
class GuideNavigator(
    private val data: TvData,
    private val channels: List<Channel>,
    private val span: Long,
    private val min: Long,
    private val max: Long,
) {
    private fun list(row: Int): List<Programme> = channels.getOrNull(row)?.let(data::programmes).orEmpty()

    fun programme(c: GuideCursor): Programme? = c.programmeStart?.let { s -> list(c.row).firstOrNull { it.start == s } }

    /** The programme on at [t] in [row], else the next one to start, else the last. */
    private fun at(row: Int, t: Long): Programme? {
        val l = list(row)
        return l.firstOrNull { t in it.start until it.end } ?: l.firstOrNull { it.start >= t } ?: l.lastOrNull()
    }

    private fun clampView(v: Long) = v.coerceIn(min, (max - span).coerceAtLeast(min))

    /** Focus [p] in [row], sliding the timeline when its start is off screen. */
    private fun land(c: GuideCursor, row: Int, p: Programme?, keepTime: Boolean): GuideCursor {
        if (p == null) return c.copy(row = row, programmeStart = null)
        val view = when {
            p.start >= c.viewStart + span || p.end <= c.viewStart -> clampView(p.start)
            else -> c.viewStart
        }
        val time = if (keepTime) c.focusTime else maxOf(p.start, view)
        return GuideCursor(view, row, p.start, time)
    }

    /** Returns null when the move leaves the grid (Left from a channel cell, Up from the first row). */
    fun right(c: GuideCursor): GuideCursor {
        val l = list(c.row)
        if (c.programmeStart == null) return land(c, c.row, at(c.row, maxOf(c.focusTime, c.viewStart)), keepTime = false)
        val i = l.indexOfFirst { it.start == c.programmeStart }
        return l.getOrNull(i + 1)?.let { land(c, c.row, it, keepTime = false) } ?: c
    }

    fun left(c: GuideCursor): GuideCursor? {
        if (c.programmeStart == null) return null
        val l = list(c.row)
        val i = l.indexOfFirst { it.start == c.programmeStart }
        val prev = l.getOrNull(i - 1)
        if (prev == null || prev.end <= min) return c.copy(programmeStart = null)
        return land(c, c.row, prev, keepTime = false)
    }

    fun up(c: GuideCursor): GuideCursor? = if (c.row == 0) null else vertical(c, c.row - 1)

    fun down(c: GuideCursor): GuideCursor = if (c.row >= channels.lastIndex) c else vertical(c, c.row + 1)

    private fun vertical(c: GuideCursor, row: Int): GuideCursor {
        if (c.programmeStart == null) return c.copy(row = row)
        // Up/Down never slide the timeline sideways.
        val p = at(row, c.focusTime) ?: return c.copy(row = row, programmeStart = null)
        return GuideCursor(c.viewStart, row, p.start, c.focusTime)
    }

    /** Space / "Now": the programme on now in the same row, with now in the middle of the view. */
    fun now(c: GuideCursor, now: Long): GuideCursor {
        val view = clampView(now - span / 2)
        val p = at(c.row, now)
        return GuideCursor(view, c.row, p?.start, now)
    }

    /** Antes / Depois: slide the view by [delta], focus following at the same row. */
    fun shift(c: GuideCursor, delta: Long): GuideCursor {
        val view = clampView(c.viewStart + delta)
        val p = at(c.row, view)
        return GuideCursor(view, c.row, p?.start, maxOf(p?.start ?: view, view))
    }
}
