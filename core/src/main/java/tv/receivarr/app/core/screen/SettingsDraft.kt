package tv.receivarr.app.core.screen

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What was picked in Settings and not saved yet: it shows as picked, and is written only by [save].
 * Leaving Settings drops it.
 */
class SettingsDraft {
    private class Change(val value: Any?, val write: suspend () -> Unit)

    private val changes = mutableStateMapOf<String, Change>()

    val dirty: Boolean get() = changes.isNotEmpty()

    @Suppress("UNCHECKED_CAST")
    fun <T> shown(key: String, saved: T): T = changes[key].let { if (it == null) saved else it.value as T }

    /** Picking what is already saved takes the change back. */
    fun <T> pick(key: String, saved: T, value: T, write: suspend (T) -> Unit) {
        if (value == saved) changes.remove(key) else changes[key] = Change(value) { write(value) }
    }

    /** Writes every change. [LANGUAGE] and then [COMPANION] go last: they rebuild the screen and reload the app. */
    suspend fun save() {
        val all = changes.entries.sortedBy { listOf(LANGUAGE, COMPANION).indexOf(it.key) }.map { it.value }
        all.forEach { it.write() }
        changes.clear()
    }

    fun discard() = changes.clear()

    companion object {
        const val LANGUAGE = "language"
        const val COMPANION = "companion"
    }
}

val LocalSettingsDraft = staticCompositionLocalOf<SettingsDraft> { error("no settings draft") }
