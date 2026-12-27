package tv.receivarr.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.delay

private val HHMM = DateTimeFormatter.ofPattern("HH:mm")

/** 24-hour clock time, e.g. "14:30". */
fun hhmm(ms: Long): String = HHMM.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

fun timeRange(start: Long, end: Long) = "${hhmm(start)} – ${hhmm(end)}"

/** Current time, updated every [periodMs]; drives progress bars and "on now". */
@Composable
fun rememberNow(periodMs: Long = 30_000): State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) {
        while (true) {
            delay(periodMs - System.currentTimeMillis() % periodMs)
            now.longValue = System.currentTimeMillis()
        }
    }
    return now
}

/** A hue from a channel's name, for one whose logo has no colour: the same as on the web (lib/logoHue.js). */
fun channelHue(name: String): Float = name.fold(0) { h, c -> (h * 31 + c.code) % 360 }.toFloat()

fun hsl(h: Float, s: Float, l: Float, alpha: Float = 1f): Color = Color.hsl(((h % 360) + 360) % 360, s, l, alpha)

/** Initials for a channel without a logo: "Sport TV 1" → "ST". */
fun initials(name: String): String =
    name.split(' ', '-', '.').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }

/** "quarta-feira, 16 dezembro" in the app's language. */
fun dayLabel(ms: Long, locale: Locale): String {
    val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return DateTimeFormatter.ofPattern("EEEE, d MMMM", locale).format(d)
}

/** Which day [ms] is relative to [now]: 0 today, -1 yesterday, 1 tomorrow, … */
fun dayOffset(ms: Long, now: Long): Long {
    val zone = ZoneId.systemDefault()
    val a = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val b = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    return ChronoUnit.DAYS.between(a, b)
}

/** "15/12" for a day that isn't yesterday, today or tomorrow. */
fun shortDate(ms: Long): String =
    DateTimeFormatter.ofPattern("dd/MM").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

/** [minutes] as "45 min", "2 h" or "1 h 20 min". */
fun minutesLabel(minutes: Int): String = durationLabel(minutes * 60_000L)

fun durationLabel(ms: Long): String {
    val min = (ms / 60_000).toInt()
    return if (min >= 60) "${min / 60} h${if (min % 60 > 0) " ${min % 60} min" else ""}" else "$min min"
}

/** A country's flag emoji from its two-letter code; a globe when unknown. */
fun flag(country: String?): String {
    val cc = country?.uppercase()?.takeIf { it.length == 2 && it.all { ch -> ch in 'A'..'Z' } } ?: return "\uD83C\uDF10"
    return cc.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}

fun sizeLabel(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    else -> "${bytes / (1L shl 20)} MB"
}

fun gbLabel(bytes: Long): String {
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 100) "%.0f GB".format(gb) else "%.1f GB".format(gb)
}
