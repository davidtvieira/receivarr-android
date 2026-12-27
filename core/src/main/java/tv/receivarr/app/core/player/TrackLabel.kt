package tv.receivarr.app.core.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import tv.receivarr.core.R
import java.util.Locale

/** "Português · 5.1", the stream's own label, or "Track 2". */
@Composable
fun trackLabel(t: TrackOption, i: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val language = t.language?.let { Locale.forLanguageTag(it).getDisplayLanguage(locale) }
        ?.replaceFirstChar { it.titlecase(locale) }
    val name = t.label ?: language ?: stringResource(R.string.tracks_n, i + 1)
    val layout = when (t.channels) {
        1 -> "Mono"
        2 -> "Stereo"
        6 -> "5.1"
        8 -> "7.1"
        else -> null
    }
    return listOfNotNull(name, layout).joinToString(" · ")
}
