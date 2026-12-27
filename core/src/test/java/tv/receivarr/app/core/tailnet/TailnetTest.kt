package tv.receivarr.app.core.tailnet

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** There is no Go library for the computer the tests run on, as on a processor the app wasn't built for. */
@RunWith(RobolectricTestRunner::class)
class TailnetTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs = app.getSharedPreferences("tailnet", Context.MODE_PRIVATE)

    @Test
    fun `without its library the switch says so and nothing crashes`() {
        val crashes = mutableListOf<Throwable>()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> synchronized(crashes) { crashes += e } }
        try {
            Tailnet.init(app)
            Tailnet.set(true)
            waitFor(Tailnet.UNAVAILABLE)
            Tailnet.set(false)
            waitFor("Off")
            Thread.sleep(300)
            assertEquals(emptyList<Throwable>(), synchronized(crashes) { crashes.toList() })
            assertEquals(0, prefs.getInt("unfinished", -1))
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
    }

    @Test
    fun `after taking the app down it is off at the next opening`() {
        prefs.edit().putBoolean("on", true).putInt("unfinished", 1).commit()
        Tailnet.init(app)
        assertFalse(prefs.getBoolean("on", true))
        assertEquals("Off", Tailnet.state.value.state)
        assertEquals(0, prefs.getInt("unfinished", -1))
    }

    @Test
    fun `where it has worked, one unfinished start is not enough`() {
        prefs.edit().putBoolean("on", true).putBoolean("signed_in", true).putInt("unfinished", 1).commit()
        Tailnet.init(app)
        waitFor(Tailnet.UNAVAILABLE)
        Tailnet.set(false)
    }

    private fun waitFor(state: String) {
        val end = System.nanoTime() + 5_000_000_000
        while (Tailnet.state.value.state != state && System.nanoTime() < end) Thread.sleep(20)
        assertEquals(state, Tailnet.state.value.state)
    }
}
