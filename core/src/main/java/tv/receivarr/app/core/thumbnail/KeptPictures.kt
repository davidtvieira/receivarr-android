package tv.receivarr.app.core.thumbnail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tv.receivarr.app.core.model.Programme

/**
 * Where the guide's pictures come from. With Dispatcharr the app never goes to another site for one:
 * the companion gives it, or there is none and the channel's logo shows. Only in Simple mode, with
 * nobody else to ask, is it the site itself.
 */
object KeptPictures {
    /** [companion]: its address, null without one. [keeps] is null until it has said whether it does. [simple]: no Dispatcharr. */
    data class Where(val companion: String? = null, val keeps: Boolean? = null, val simple: Boolean = false)

    val where = MutableStateFlow(Where())
    private const val PATH = "/thumbnail"

    /** What to ask for the picture at [url]; null: nobody may be asked. */
    fun address(url: String, w: Where = where.value): String? {
        // Dispatcharr's own pictures are asked of it, like the logos.
        if (w.simple || url.toHttpUrlOrNull()?.encodedPath?.startsWith("/api/") == true) return url
        val base = w.companion?.takeIf { w.keeps != false && url.startsWith("http") }?.let { "$it$PATH".toHttpUrlOrNull() }
        return base?.newBuilder()?.addQueryParameter("u", url)?.build()?.toString()
    }
}

/** The programme's picture, when there is one that may be asked for. */
val Programme.picture: String?
    @Composable get() {
        val where by KeptPictures.where.collectAsState()
        return image?.takeIf { KeptPictures.address(it, where) != null }
    }
