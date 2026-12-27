package tv.receivarr.app.core.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tv.receivarr.app.core.model.Channel
import java.security.MessageDigest

/** A PIN asked for: what for (a channel, or Settings), and what happens after. */
class PinRequest(val channel: Channel?, val onOk: () -> Unit, val onCancel: () -> Unit)

/**
 * Parental lock, on this TV only: a 4-digit PIN (kept hashed) and the channels that need it.
 * Playing a locked channel asks for the PIN once; it stays unlocked until the app is left.
 * The prompt itself is drawn by the UI from [request].
 */
class Parental(private val settings: DeviceSettings, private val scope: CoroutineScope) {

    val pinHash: StateFlow<String?> = settings.pinHash.stateIn(scope, SharingStarted.Eagerly, null)
    val locked: StateFlow<Set<String>> = settings.lockedChannels.stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val _request = MutableStateFlow<PinRequest?>(null)
    val request: StateFlow<PinRequest?> = _request.asStateFlow()

    private val unlocked = mutableSetOf<String>()

    private val _allUnlocked = MutableStateFlow(false)
    /** Settings' "Unlock all": no channel asks for the PIN until the app is left. */
    val allUnlocked: StateFlow<Boolean> = _allUnlocked.asStateFlow()

    val hasPin: Boolean get() = pinHash.value != null

    fun isLocked(channel: Channel): Boolean = hasPin && channel.id in locked.value

    /** Locked and not yet unlocked this time. */
    fun needsPin(channel: Channel): Boolean = isLocked(channel) && !_allUnlocked.value && channel.id !in unlocked

    /** Runs [onOk] now, or once the right PIN is entered for a locked [channel]. */
    fun guard(channel: Channel, onCancel: () -> Unit = {}, onOk: () -> Unit) {
        if (!needsPin(channel)) return onOk()
        _request.value = PinRequest(channel, onOk = {
            unlocked += channel.id
            onOk()
        }, onCancel = onCancel)
    }

    /** Asks for the PIN for something other than a channel (changing the lock in Settings). */
    fun ask(onCancel: () -> Unit = {}, onOk: () -> Unit) {
        if (!hasPin) return onOk()
        _request.value = PinRequest(null, onOk, onCancel)
    }

    /** True and closes the prompt when [pin] is right. */
    fun submit(pin: String): Boolean {
        val r = _request.value ?: return false
        if (hash(pin) != pinHash.value) return false
        _request.value = null
        r.onOk()
        return true
    }

    fun cancel() {
        val r = _request.value ?: return
        _request.value = null
        r.onCancel()
    }

    /** Leaving the app locks everything again. */
    fun relock() {
        unlocked.clear()
        _allUnlocked.value = false
    }

    /** Every locked channel plays without the PIN until [relock] (leaving the app). Ask first. */
    fun unlockAll() {
        _allUnlocked.value = true
    }

    fun setPin(pin: String?) = scope.launch {
        settings.savePinHash(pin?.let(::hash))
        if (pin == null) settings.saveLockedChannels(emptySet())
        unlocked.clear()
    }

    fun setLocked(id: String, on: Boolean) = scope.launch {
        settings.saveLockedChannels(if (on) locked.value + id else locked.value - id)
    }

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("receivarr:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }
}
