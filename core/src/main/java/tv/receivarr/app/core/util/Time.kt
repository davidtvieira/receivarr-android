package tv.receivarr.app.core.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

const val MINUTE_MS = 60_000L
const val HOUR_MS = 60 * MINUTE_MS
const val DAY_MS = 24 * HOUR_MS

/** The current time, now and then every [everyMs]; keeps "on now" lists and progress fresh. */
fun ticker(everyMs: Long = 30_000): Flow<Long> = flow {
    while (true) {
        emit(System.currentTimeMillis())
        delay(everyMs)
    }
}

/** An ISO date-time as epoch ms, or null. One without a zone is UTC (as Dispatcharr writes some). */
fun isoMillis(text: String?): Long? {
    if (text.isNullOrBlank()) return null
    return runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }
        .recoverCatching { Instant.parse(text).toEpochMilli() }
        .recoverCatching { LocalDateTime.parse(text.replace(' ', 'T')).toInstant(ZoneOffset.UTC).toEpochMilli() }
        .getOrNull()
}
