package tv.receivarr.app.core.data

import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.receivarr.core.R

/**
 * The one toast on screen. Warnings and errors are never replaced by a
 * confirmation; the host hides each after its kind's duration.
 */
class Toasts {
    private companion object {
        const val QUIET_NS = 30_000_000_000L
    }

    enum class Kind(val durationMs: Long) { INFO(2_500), WARNING(5_000), ERROR(6_000) }

    data class Toast(val kind: Kind, val text: Text, val id: Long = System.nanoTime())

    /** A string resource, translated at display time; so are any of [args] that are texts themselves. */
    data class Text(@StringRes val id: Int, val args: List<Any> = emptyList())

    enum class Message(@StringRes val res: Int) {
        DispatcharrUnreachable(R.string.unreachable_dispatcharr),
        CompanionUnreachable(R.string.unreachable_companion),
    }

    private val _current = MutableStateFlow<Toast?>(null)
    val current: StateFlow<Toast?> = _current.asStateFlow()

    fun info(@StringRes id: Int, vararg args: Any) = show(Toast(Kind.INFO, Text(id, args.toList())))
    /** [what] failed, and [why]. */
    fun failed(@StringRes what: Int, why: Throwable?) = error(R.string.toast_reason, Text(what), Text(errorText(why)))
    fun error(@StringRes id: Int, vararg args: Any) = show(Toast(Kind.ERROR, Text(id, args.toList())))
    /** Not said while [unreachable] has just said it, with more to it. */
    fun error(m: Message) {
        if (System.nanoTime() >= quietUntil) error(m.res)
    }

    private var quietUntil = Long.MIN_VALUE

    /** A check of the servers found one not answering. */
    fun unreachable(@StringRes id: Int, vararg args: Any) {
        quietUntil = System.nanoTime() + QUIET_NS
        show(Toast(Kind.ERROR, Text(id, args.toList())))
    }

    fun dismiss(id: Long) {
        if (_current.value?.id == id) _current.value = null
    }

    private fun show(t: Toast) {
        val cur = _current.value
        if (t.kind == Kind.INFO && cur != null && cur.kind != Kind.INFO) return
        _current.value = t
    }
}
