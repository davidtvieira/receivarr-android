package tv.receivarr.app.core

import tv.receivarr.app.core.data.UpdateCheck
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import tv.receivarr.core.R
import tv.receivarr.app.core.data.Updates
import tv.receivarr.app.core.data.isNewerVersion
import tv.receivarr.app.support.AppTest

/** Updating from GitHub releases. */
class UpdatesTest : AppTest() {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun updates(version: String = "1.0.0", repo: String = "me/receivarr") =
        Updates(context, app.session, app.toasts, app.scope, version, "receivarr-tv", repo, server.url)

    private fun release(tag: String) {
        server.release = """{"tag_name":"$tag","assets":[{"browser_download_url":"${server.url}/sums.txt"},{"browser_download_url":"${server.url}/download/receivarr-mobile-1.apk"},
            {"browser_download_url":"${server.url}/download/receivarr-tv-1.apk"}]}"""
    }

    @Test fun `versions compare by number, not by text`() {
        assertTrue(isNewerVersion("v1.10.0", "1.9.0"))
        assertTrue(isNewerVersion("1.0.1", "1.0"))
        assertFalse(isNewerVersion("v1.0.0", "1.0.0-debug"))
        assertFalse(isNewerVersion("0.9", "1.0"))
    }

    @Test fun `a newer release with an APK is offered`() {
        release("v1.1.0")
        val u = updates()
        await { u.check() }
        assertEquals("v1.1.0", u.available.value?.id)
        assertEquals("${server.url}/download/receivarr-tv-1.apk", u.available.value?.apk)
    }

    @Test fun `the same release, or no repository, offers nothing`() {
        release("v1.0.0")
        val same = updates()
        await { same.check() }
        assertNull(same.available.value)
        release("v2.0.0")
        val off = updates(repo = "")
        await { off.check() }
        assertNull(off.available.value)
    }

    @Test fun `installing downloads the APK and hands it to the system`() {
        release("v1.1.0")
        val u = updates()
        await { u.check() }
        u.install()
        var intent: Intent? = null
        waitFor("the installer") { shadowOf(context).nextStartedActivity?.also { intent = it } != null || intent != null }
        assertEquals("application/vnd.android.package-archive", intent?.type)
        assertEquals(1, server.asked("GET", "/download/receivarr-tv-1.apk").size)
    }

    @Test fun `asking says what was found, and offers again what was put off`() {
        release("v1.1.0")
        val u = updates()
        var found: UpdateCheck? = null
        u.dismiss("v1.1.0")
        await { found = u.look() }
        assertEquals(UpdateCheck.NEWER, found)
        assertNull(u.dismissed.value)
        release("v1.0.0")
        await { found = u.look() }
        assertEquals(UpdateCheck.CURRENT, found)
        server.failOnce["/repos/"] = 500
        await { found = u.look() }
        assertEquals(UpdateCheck.FAILED, found)
        await { found = updates(repo = "").look() }
        assertEquals(UpdateCheck.OFF, found)
    }

    @Test fun `a failed download says so`() {
        release("v1.1.0")
        server.failOnce["/download/"] = 500
        val u = updates()
        await { u.check() }
        u.install()
        waitFor { app.toasts.current.value?.text?.id == R.string.update_failed }
    }
}
