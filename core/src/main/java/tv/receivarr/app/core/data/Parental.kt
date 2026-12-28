package tv.receivarr.app.core.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
class Parental(
    private val settings: DeviceSettings,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {

    val pinHash: StateFlow<String?> = settings.pinHash.stateIn(scope, SharingStarted.Eagerly, null)
    val locked: StateFlow<Set<String>> = settings.lockedChannels.stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val _request = MutableStateFlow<PinRequest?>(null)
    val request: StateFlow<PinRequest?> = _request.asStateFlow()

    private val unlocked = mutableSetOf<String>()

    /** Wrong PINs in a row, and when the last one was; kept, so opening the app again doesn't start over. */
    private var tries = 0 to 0L

    init {
        scope.launch { settings.pinTries.first().let { if (tries.first == 0) tries = it } }
    }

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

    /**
     * Seconds until another PIN may be tried; 0 = now. From the fifth wrong one in a row, each makes
     * the next wait: 30 s, then twice as long every time, up to 15 min.
     */
    fun waitSeconds(): Int {
        val (count, at) = tries
        if (count < FREE_TRIES) return 0
        val wait = (WAIT_MS shl (count - FREE_TRIES).coerceAtMost(5)).coerceAtMost(MOST_MS)
        return ((at + wait - now()).coerceIn(0, wait) + 999).div(1000).toInt()
    }

    /** True and closes the prompt when [pin] is right; never while there is a wait. */
    fun submit(pin: String): Boolean {
        val r = _request.value ?: return false
        if (waitSeconds() > 0) return false
        if (hash(pin) != pinHash.value) {
            count(tries.first + 1)
            return false
        }
        if (tries.first > 0) count(0)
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

    private fun count(wrong: Int) {
        val at = now()
        tries = wrong to at
        scope.launch { settings.savePinTries(wrong, at) }
    }

    private companion object {
        const val FREE_TRIES = 5
        const val WAIT_MS = 30_000L
        const val MOST_MS = 15 * 60_000L
    }

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("receivarr:$pin".toByteArray())
            .joinToString("") { "%02x".format(it) }
}
