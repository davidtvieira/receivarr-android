package tv.receivarr.app.core.util

import java.text.Normalizer

/** Lower case without accents, for matching what was typed: "Música" → "musica". */
fun String.fold(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
