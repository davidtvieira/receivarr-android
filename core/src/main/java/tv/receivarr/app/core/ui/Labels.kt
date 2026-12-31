package tv.receivarr.app.core.ui

import tv.receivarr.app.core.net.AgentKind
import androidx.annotation.StringRes
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.graphics.Color
import tv.receivarr.app.core.data.VideoDecoder
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.data.Accent
import tv.receivarr.app.core.data.BufferSize
import tv.receivarr.core.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val DAY_MS = 24 * 60 * 60_000L

/** With the companion the history is the same on every device, and so is clearing it. */
fun clearHint(companion: Boolean) = if (companion) R.string.settings_clear_hint_all else R.string.settings_clear_hint

fun accentLabel(a: Accent) = when (a) {
    Accent.MONO -> R.string.accent_mono
    Accent.GREEN -> R.string.accent_green
    Accent.OCEAN -> R.string.accent_ocean
    Accent.VIOLET -> R.string.accent_violet
    Accent.AMBER -> R.string.accent_amber
}

fun bufferLabel(b: BufferSize) = when (b) {
    BufferSize.AUTO -> R.string.buffer_auto
    BufferSize.SMALL -> R.string.buffer_small
    BufferSize.MEDIUM -> R.string.buffer_medium
    BufferSize.LARGE -> R.string.buffer_large
    BufferSize.HUGE -> R.string.buffer_huge
}

/** The servers call them "Provider N"; shown in the app's language. */
@Composable
fun providerName(name: String): String =
    Regex("^Provider (\\d+)$").matchEntire(name)?.let { stringResource(R.string.provider_n, it.groupValues[1].toInt()) } ?: name

/** When [expires] is, written out in the app's language. */
@Composable
fun longDate(expires: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
        .format(Instant.ofEpochMilli(expires).atZone(ZoneId.systemDefault()))
}

/** Whole days, as Dispatcharr counts them; below 0 it has ended. */
fun daysLeft(expires: Long, now: Long = System.currentTimeMillis()) = Math.floorDiv(expires - now, DAY_MS).toInt()

/** A subscription with [days] left, in words. */
@Composable
fun expiryText(days: Int): String = when {
    days < 0 -> stringResource(R.string.account_expired)
    days == 0 -> stringResource(R.string.account_ends_today)
    else -> pluralStringResource(R.plurals.account_days_left, days, days)
}

@Composable
fun expiryColour(days: Int): Color = when {
    days < 14 -> LocalColors.current.danger
    days < 45 -> LocalColors.current.warning
    else -> Color(0xFF3BA882)
}

fun levelLabel(level: Int) = when {
    level >= 10 -> R.string.level_admin
    level >= 1 -> R.string.level_standard
    else -> R.string.level_streamer
}

fun decoderLabel(d: VideoDecoder) = when (d) {
    VideoDecoder.HARDWARE -> R.string.decoder_hardware
    VideoDecoder.SOFTWARE -> R.string.decoder_software
}

@StringRes
fun agentLabel(k: AgentKind): Int = when (k) {
    AgentKind.RECEIVARR -> R.string.agent_receivarr
    AgentKind.VLC -> R.string.agent_vlc
    AgentKind.FIREFOX -> R.string.agent_firefox
    AgentKind.CUSTOM -> R.string.agent_custom
}
