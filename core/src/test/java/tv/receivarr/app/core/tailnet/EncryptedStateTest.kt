package tv.receivarr.app.core.tailnet

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import tv.receivarr.app.core.data.SecretBox

@RunWith(RobolectricTestRunner::class)
class EncryptedStateTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val stored get() = context.getSharedPreferences("tailnet-state", Context.MODE_PRIVATE).all
    private fun key(byte: Int) = SecretKeySpec(ByteArray(32) { byte.toByte() }, "AES")

    @Before fun useATestKey() {
        SecretBox.key = { key(1) }
    }

    @Test fun `what is saved can be read back and is not readable on disk`() {
        EncryptedState(context).write("_machinekey", "privkey:abc123")
        assertEquals("privkey:abc123", EncryptedState(context).read("_machinekey"))
        assertFalse(stored.values.single().toString().contains("abc123"))
    }

    @Test fun `writing nothing removes it`() {
        val state = EncryptedState(context)
        state.write("profile", "x")
        state.write("profile", "")
        assertEquals("", state.read("profile"))
        assertEquals(0, stored.size)
    }

    @Test fun `with another key it reads as not there`() {
        EncryptedState(context).write("profile", "x")
        SecretBox.key = { key(2) }
        assertEquals("", EncryptedState(context).read("profile"))
    }

    @Test fun `without a Keystore nothing is written`() {
        SecretBox.key = { error("no keystore") }
        assertThrows(java.io.IOException::class.java) { EncryptedState(context).write("profile", "x") }
        assertEquals(0, stored.size)
    }
}
