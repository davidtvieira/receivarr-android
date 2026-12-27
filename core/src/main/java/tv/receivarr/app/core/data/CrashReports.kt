package tv.receivarr.app.core.data

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What went wrong when the app last crashed, kept on the device for the viewer to send if they
 * choose: nothing leaves by itself. Addresses and logins are blanked before it is written.
 */
object CrashReports {
    private const val FILE = "crash.txt"
    private const val UNSEEN = "crash.new"
    private const val MAX = 16_000

    /** The login and server names in use, blanked wherever they appear. */
    @Volatile var secrets: List<String> = emptyList()

    /** [about]: the app's version and the device, the report's first line. The system's own handling follows. */
    fun install(dir: File, about: String) {
        val next = Thread.getDefaultUncaughtExceptionHandler()
        if (next is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(dir, about, next))
    }

    private class Handler(private val dir: File, private val about: String, private val next: Thread.UncaughtExceptionHandler?) :
        Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            // Never a crash of its own (no memory left, a full disk).
            runCatching {
                File(dir, FILE).writeText(report(about, t.name, e, System.currentTimeMillis()))
                File(dir, UNSEEN).writeText("")
            }
            next?.uncaughtException(t, e)
        }
    }

    fun report(about: String, thread: String, error: Throwable, time: Long): String {
        val at = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date(time))
        return scrub("$about\n$at\nThread: $thread\n\n${error.stackTraceToString()}", secrets).take(MAX)
    }

    fun read(dir: File): String? = File(dir, FILE).takeIf { it.exists() }?.readText()

    /** True once after a crash: for telling the viewer there is a report. */
    fun takeNew(dir: File): Boolean = File(dir, UNSEEN).delete()

    fun clear(dir: File) {
        File(dir, FILE).delete()
        File(dir, UNSEEN).delete()
    }

    private val address = Regex("""\b[a-zA-Z][a-zA-Z0-9+.-]*://[^\s"')\]]+""")
    private val streamPath = Regex("""/(live|timeshift|movie|series)/[^/\s]+/[^/\s]+""")
    private val field = Regex("""\b(username|password|user|pass|token|key)=[^&\s"']+""", RegexOption.IGNORE_CASE)
    private val email = Regex("""[\w.+-]+@[\w-]+\.[\w.]+""")
    private val ip = Regex("""\b(\d{1,3}\.){3}\d{1,3}(:\d+)?\b""")
    private val host = Regex("""(resolve host|connect to|Hostname) "?[\w.-]+\.[a-zA-Z]{2,}(/[\d.]+)?(:\d+)?"?""")

    fun scrub(text: String, secrets: List<String> = emptyList()): String {
        var out = address.replace(text, "<address>")
        out = streamPath.replace(out) { "/${it.groupValues[1]}/<login>" }
        out = field.replace(out) { "${it.groupValues[1]}=<hidden>" }
        out = email.replace(out, "<email>")
        out = host.replace(out) { "${it.groupValues[1]} <host>" }
        out = ip.replace(out, "<ip>")
        for (s in secrets.filter { it.length >= 3 }.sortedByDescending { it.length }) out = out.replace(s, "<hidden>", ignoreCase = true)
        return out
    }
}
