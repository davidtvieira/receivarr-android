package tv.receivarr.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.model.Programme
import tv.receivarr.core.R

/** "S26E345" → ["Season 26", "Episode 345"]; anything else as given, as one tag. */
@Composable
fun episodeParts(raw: String?): List<String> {
    val e = raw?.trim().orEmpty().ifEmpty { return emptyList() }
    // XMLTV's own numbering (xmltv_ns: "0.45." = season 1, episode 46, counted from 0).
    Regex("^(\\d*)\\s*\\.\\s*(\\d*)\\s*\\.?.*$").find(e)?.let { ns ->
        val season = ns.groupValues[1].toIntOrNull()?.let { stringResource(R.string.season_n, it + 1) }
        val episode = ns.groupValues[2].toIntOrNull()?.let { stringResource(R.string.episode_n, it + 1) }
        return listOfNotNull(season, episode)
    }
    val m = Regex("^S(\\d+)\\s*E?(\\d+)?$", RegexOption.IGNORE_CASE).find(e) ?: return listOf(e)
    val season = stringResource(R.string.season_n, m.groupValues[1].toInt())
    val episode = m.groupValues[2].takeIf { it.isNotEmpty() }?.let { stringResource(R.string.episode_n, it.toInt()) }
    return listOfNotNull(season, episode)
}

/** Drops a leading "S2 E5 – Title" / "S1 — Title" line some guides add. */
fun cleanDescription(p: Programme): String =
    p.description.replace(Regex("^S\\d+\\s*(E\\d+)?\\s*[—–-][^\\n]*\\n?"), "").trim()
