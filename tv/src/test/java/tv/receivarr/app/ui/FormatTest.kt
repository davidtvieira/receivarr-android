package tv.receivarr.app.ui

import tv.receivarr.app.core.ui.flag
import tv.receivarr.app.core.ui.durationLabel
import tv.receivarr.app.core.ui.minutesLabel
import tv.receivarr.app.core.ui.dayOffset
import tv.receivarr.app.core.ui.initials
import tv.receivarr.core.R as CoreR
import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.core.data.Toasts
import tv.receivarr.app.core.util.DAY_MS

/** How times, names and messages read on screen. */
class FormatTest {
    @Test fun `durations read as hours and minutes`() {
        assertEquals("45 min", minutesLabel(45))
        assertEquals("2 h", minutesLabel(120))
        assertEquals("1 h 20 min", durationLabel(80 * 60_000L))
    }

    @Test fun `a channel without a logo shows initials`() {
        assertEquals("ST", initials("Sport TV 1"))
        assertEquals("N", initials("news"))
    }

    @Test fun `a country code becomes its flag, anything else a globe`() {
        assertEquals("\uD83C\uDDF5\uD83C\uDDF9", flag("pt"))
        assertEquals("\uD83C\uDF10", flag(null))
        assertEquals("\uD83C\uDF10", flag("1x"))
    }

    @Test fun `days are counted from today`() {
        val noon = java.time.LocalDate.now().atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(0, dayOffset(noon, noon))
        assertEquals(1, dayOffset(noon + DAY_MS, noon))
        assertEquals(-1, dayOffset(noon - DAY_MS, noon))
    }

    @Test fun `an error stays on screen over a confirmation`() {
        val toasts = Toasts()
        toasts.error(CoreR.string.update_failed)
        toasts.info(CoreR.string.fav_added)
        assertEquals(CoreR.string.update_failed, toasts.current.value?.text?.id)
        toasts.dismiss(toasts.current.value!!.id)
        toasts.info(CoreR.string.fav_added)
        assertEquals(CoreR.string.fav_added, toasts.current.value?.text?.id)
    }
}
