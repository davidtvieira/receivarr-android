package tv.receivarr.app.core

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.app.core.data.CrashReports

/** The crash report: written when the app dies, with nothing in it that gives away a login or a server. */
class CrashReportsTest {
    private val before = Thread.getDefaultUncaughtExceptionHandler()
    private val dir: File = createTempDirectory("crash").toFile()

    @After fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(before)
        CrashReports.secrets = emptyList()
        dir.deleteRecursively()
    }

    @Test fun `a crash is written down and then left to the system`() {
        var passedOn: Throwable? = null
        Thread.setDefaultUncaughtExceptionHandler { _, e -> passedOn = e }
        CrashReports.install(dir, "Receivarr 1.0 · Android 15")
        CrashReports.install(dir, "again")
        val error = IllegalStateException("boom")
        Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), error)

        assertEquals(error, passedOn)
        val report = CrashReports.read(dir)!!
        assertTrue(report.startsWith("Receivarr 1.0 · Android 15\n"))
        assertTrue("IllegalStateException: boom" in report)
        assertTrue(CrashReports.takeNew(dir))
        assertFalse(CrashReports.takeNew(dir))
        CrashReports.clear(dir)
        assertNull(CrashReports.read(dir))
    }

    @Test fun `addresses, logins and emails are blanked`() {
        val dirty = """
            Failed http://tv.example.com:8080/live/maria/s3cret/12.ts
            GET /player_api.php?username=maria&password=s3cret
            path /timeshift/maria/s3cret/60/x
            Unable to resolve host "tv.example.com": No address
            failed to connect to 192.168.1.20:9191
            mail me@example.org
        """.trimIndent()
        val clean = CrashReports.scrub(dirty)
        for (leak in listOf("maria", "s3cret", "example", "192.168", "9191")) assertFalse("$leak in $clean", leak in clean)
        assertTrue("/timeshift/<login>/60/x" in clean)
    }

    @Test fun `the login in use is blanked wherever it turns up`() {
        val clean = CrashReports.scrub("No profile for Maria on myserver", listOf("maria", "myserver", "ab"))
        assertEquals("No profile for <hidden> on <hidden>", clean)
    }
}
