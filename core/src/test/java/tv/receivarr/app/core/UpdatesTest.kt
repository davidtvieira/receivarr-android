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
import tv.receivarr.app.core.data.isNewerDevBuild
import tv.receivarr.app.core.data.isNewerVersion
import tv.receivarr.app.support.AppTest

/** Updating from GitHub releases. */
class UpdatesTest : AppTest() {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun updates(version: String = "1.0.0", repo: String = "me/receivarr", abi: String = "arm64-v8a") =
        Updates(context, app.session, app.toasts, app.scope, version, "receivarr-tv", repo, server.url, abi)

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

    @Test fun `the APK for the device's processor is taken, else the normal one`() {
        val names = listOf("receivarr-arm64-v8a-mobile-1.apk", "receivarr-arm64-v8a-tv-1.apk", "receivarr-tv-1.apk", "receivarr-x86_64-tv-1.apk")
        server.release = """{"tag_name":"v1.1.0","assets":[${names.joinToString { """{"browser_download_url":"${server.url}/download/$it"}""" }}]}"""
        for ((abi, name) in listOf("arm64-v8a" to names[1], "x86_64" to names[3], "armeabi-v7a" to names[2], "" to names[2])) {
            val u = updates(abi = abi)
            await { u.check() }
            assertEquals("${server.url}/download/$name", u.available.value?.apk)
        }
        // What 0.1.0-beta looks for: the first name that starts like this has to be the normal APK.
        assertEquals("receivarr-tv-1.apk", names.first { it.startsWith("receivarr-tv") })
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

    private fun devBuild(version: String) {
        server.devRelease = """{"tag_name":"dev","name":"Receivarr $version","prerelease":true,"assets":[
            {"browser_download_url":"${server.url}/download/receivarr-arm64-v8a-tv-$version.apk"},{"browser_download_url":"${server.url}/download/receivarr-tv-$version.apk"}]}"""
    }

    private fun devApp(version: String) =
        Updates(context, app.session, app.toasts, app.scope, version, "receivarr-tv", "me/receivarr", server.url, "arm64-v8a", dev = true)

    @Test fun `dev builds compare by version, then by their number`() {
        assertTrue(isNewerDevBuild("0.1.3-dev.10", "0.1.3-dev.9"))
        assertTrue(isNewerDevBuild("0.1.4-dev.2", "0.1.3-dev.9"))
        assertFalse(isNewerDevBuild("0.1.3-dev.9", "0.1.3-dev.9"))
        assertFalse(isNewerDevBuild("0.1.3-dev.12", "0.1.4-dev.2"))
    }

    @Test fun `Receivarr Dev is offered dev builds only, and the published app never one`() {
        release("v9.0.0")
        devBuild("0.1.3-dev.10")
        val u = devApp("0.1.3-dev.9")
        await { u.check() }
        assertEquals("0.1.3-dev.10", u.available.value?.id)
        assertEquals("${server.url}/download/receivarr-arm64-v8a-tv-0.1.3-dev.10.apk", u.available.value?.apk)
        val same = devApp("0.1.3-dev.10")
        await { same.check() }
        assertNull(same.available.value)
        release("v0.1.2-beta")
        val published = updates("0.1.2-beta")
        await { published.check() }
        assertNull(published.available.value)
    }

    @Test fun `a dev build replaced since it was offered installs the newer one, and none at all is no crash`() {
        devBuild("0.1.3-dev.10")
        val u = devApp("0.1.3-dev.9")
        await { u.check() }
        devBuild("0.1.3-dev.11")
        u.install()
        waitFor("the installer") { shadowOf(context).nextStartedActivity != null }
        assertEquals(1, server.asked("GET", "/download/receivarr-arm64-v8a-tv-0.1.3-dev.11.apk").size)
        server.devRelease = null
        await { u.check() }
        assertNull(u.available.value)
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

    @Test fun `a file far too large for an app is given up on`() {
        release("v1.1.0")
        val u = Updates(context, app.session, app.toasts, app.scope, "1.0.0", "receivarr-tv", "me/receivarr", server.url, "arm64-v8a", largest = 2)
        await { u.check() }
        u.install()
        waitFor { app.toasts.current.value?.text?.id == R.string.update_failed }
        assertFalse(java.io.File(context.cacheDir, "updates/receivarr.apk").exists())
    }
}
