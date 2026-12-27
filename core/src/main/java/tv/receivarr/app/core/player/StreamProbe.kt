package tv.receivarr.app.core.player

import okhttp3.Request
import tv.receivarr.core.R
import tv.receivarr.app.core.data.Toasts
import tv.receivarr.app.core.net.Http
import tv.receivarr.app.core.net.await

/**
 * Asks a stream's address directly why it won't play: the sentence to show when the account or
 * the provider is out of streams, null for anything else (worth a retry).
 */
internal suspend fun limitRefusal(url: String, accountMax: Int?): Toasts.Text? = runCatching {
    Http.client.newCall(Request.Builder().url(url).build()).await().use { res ->
        if (res.isSuccessful) return@use null
        when {
            res.code == 429 -> {
                val n = Regex("\\((\\d+) concurrent").find(res.body.string())?.groupValues?.get(1)?.toIntOrNull()
                val max = n ?: accountMax ?: 1
                Toasts.Text(R.string.player_limit, listOf(max, max))
            }
            res.code == 503 && res.body.string().contains("connection limit", ignoreCase = true) ->
                Toasts.Text(R.string.player_provider_full)
            else -> null
        }
    }
}.getOrNull()
