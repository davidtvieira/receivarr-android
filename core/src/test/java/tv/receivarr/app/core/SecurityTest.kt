package tv.receivarr.app.core

import androidx.datastore.preferences.core.edit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.data.SecretBox
import tv.receivarr.app.core.net.isExposedHttp
import tv.receivarr.app.support.AppTest
import kotlinx.coroutines.flow.first

/** The stored password, and warning about addresses where it would travel in the clear. */
class SecurityTest : AppTest() {

    @Test fun `the password is stored encrypted and read back`() {
        await { app.settings.saveCredentials(login) }
        val stored = await { app.settings.storedValues() }
        assertFalse(stored.any { it == "secret" })
        assertEquals(login, await { app.settings.credentials.first() })
    }

    @Test fun `a password saved by an older version is encrypted at start`() {
        await { app.settings.savePlainPassword(Credentials("ana", "secret")) }
        assertEquals(login, await { app.settings.credentials.first() })
        await { app.settings.encryptOldPassword() }
        assertFalse(await { app.settings.storedValues() }.any { it == "secret" })
        assertEquals(login, await { app.settings.credentials.first() })
    }

    @Test fun `the same text never seals twice the same, and damage is refused`() {
        val a = SecretBox.seal("secret")!!
        assertNotEquals(a, SecretBox.seal("secret"))
        assertEquals("secret", SecretBox.open(a))
        assertNull(SecretBox.open("not sealed"))
    }

    @Test fun `only plain http beyond the home network is exposed`() {
        for (url in listOf(
            "https://tv.example.com", "http://192.168.1.2:8998", "http://10.0.0.5", "http://172.20.0.1:9191",
            "http://100.90.1.1", "http://127.0.0.1:1", "http://nas:9191", "http://nas.local", "http://box.tail1.ts.net", "http://[fd00::1]:80",
        )) assertFalse(url, isExposedHttp(url))
        for (url in listOf("http://tv.example.com:8998", "http://8.8.8.8", "http://172.32.0.1", "http://[2001:db8::1]")) assertTrue(url, isExposedHttp(url))
    }
}
