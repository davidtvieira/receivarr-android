package tv.receivarr.app.core.data

import androidx.annotation.StringRes
import java.io.IOException
import java.net.SocketTimeoutException
import tv.receivarr.app.core.net.HttpException
import tv.receivarr.app.core.net.RecordingRefused
import tv.receivarr.core.R

/** What went wrong with a request, in a few words anyone understands. The web app says the same (lib/errorText.js). */
@StringRes
fun errorText(e: Throwable?): Int = when (e) {
    is HttpException -> errorText(e.code)
    is RecordingRefused -> errorText(e.code)
    is SocketTimeoutException -> R.string.err_timeout
    is IOException -> R.string.err_offline
    else -> R.string.rec_failed
}

@StringRes
fun errorText(code: Int): Int = when (code) {
    400 -> R.string.err_400
    401, 403 -> R.string.err_403
    404 -> R.string.err_404
    408, 504 -> R.string.err_timeout
    429 -> R.string.err_429
    502, 503 -> R.string.err_503
    in 500..599 -> R.string.err_500
    else -> R.string.rec_failed
}
