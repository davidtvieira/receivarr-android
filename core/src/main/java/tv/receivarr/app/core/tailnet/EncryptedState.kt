package tv.receivarr.app.core.tailnet

import android.content.Context
import java.io.IOException
import tailnet.Secrets
import tv.receivarr.app.core.data.SecretBox

/**
 * Tailscale's keys and state, each sealed with the Android Keystore key before it is written.
 * Without a working Keystore nothing is kept.
 */
internal class EncryptedState(context: Context) : Secrets {
    private val prefs = context.getSharedPreferences("tailnet-state", Context.MODE_PRIVATE)

    /** "" for what isn't there, or can no longer be opened (then Tailscale asks to sign in again). */
    override fun read(key: String): String = prefs.getString(key, null)?.let(SecretBox::open).orEmpty()

    override fun write(key: String, value: String) {
        val edit = prefs.edit()
        if (value.isEmpty()) edit.remove(key)
        else edit.putString(key, SecretBox.seal(value) ?: throw IOException("the Keystore can't encrypt"))
        if (!edit.commit()) throw IOException("could not save")
    }

    fun clear() {
        prefs.edit().clear().commit()
    }
}
