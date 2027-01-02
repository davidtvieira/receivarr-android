package tv.receivarr.app.core

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import tv.receivarr.app.core.data.Updates
import tv.receivarr.app.core.data.isNewerDevBuild
import tv.receivarr.app.support.AppTest

/**
 * Receivarr Dev updating from dev builds. Apart from [UpdatesTest]: FileProvider remembers the folder of the first test that
 * hands a file to the installer, so only one test in each class can.
 */
class DevUpdatesTest : AppTest() {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun devBuild(version: String) {
        server.devRelease = """{"tag_name":"dev","name":"Receivarr $version","prerelease":true,"assets":[
            {"browser_download_url":"${server.url}/download/receivarr-arm64-v8a-tv-$version.apk"},{"browser_download_url":"${server.url}/download/receivarr-tv-$version.apk"}]}"""
    }

    private fun app(version: String, dev: Boolean = true) =
        Updates(context, app.session, app.toasts, app.scope, version, "receivarr-tv", "me/receivarr", server.url, "arm64-v8a", dev = dev)

    @Test fun `dev builds compare by version, then by their number`() {
        assertTrue(isNewerDevBuild("0.1.3-dev.10", "0.1.3-dev.9"))
        assertTrue(isNewerDevBuild("0.1.4-dev.2", "0.1.3-dev.9"))
        assertFalse(isNewerDevBuild("0.1.3-dev.9", "0.1.3-dev.9"))
        assertFalse(isNewerDevBuild("0.1.3-dev.12", "0.1.4-dev.2"))
    }

    @Test fun `Receivarr Dev is offered dev builds only, and the published app never one`() {
        server.release = """{"tag_name":"v9.0.0","assets":[{"browser_download_url":"${server.url}/download/receivarr-tv-9.apk"}]}"""
        devBuild("0.1.3-dev.10")
        val u = app("0.1.3-dev.9")
        await { u.check() }
        assertEquals("0.1.3-dev.10", u.available.value?.id)
        assertEquals("${server.url}/download/receivarr-arm64-v8a-tv-0.1.3-dev.10.apk", u.available.value?.apk)
        val same = app("0.1.3-dev.10")
        await { same.check() }
        assertNull(same.available.value)
        server.release = """{"tag_name":"v0.1.2-beta","assets":[{"browser_download_url":"${server.url}/download/receivarr-tv-0.apk"}]}"""
        val published = app("0.1.2-beta", dev = false)
        await { published.check() }
        assertNull(published.available.value)
    }

    @Test fun `a dev build replaced since it was offered installs the newer one, and none at all is no crash`() {
        devBuild("0.1.3-dev.10")
        val u = app("0.1.3-dev.9")
        await { u.check() }
        devBuild("0.1.3-dev.11")
        u.install()
        waitFor("the installer") { shadowOf(context).nextStartedActivity != null }
        assertEquals(1, server.asked("GET", "/download/receivarr-arm64-v8a-tv-0.1.3-dev.11.apk").size)
        server.devRelease = null
        await { u.check() }
        assertNull(u.available.value)
    }
}
