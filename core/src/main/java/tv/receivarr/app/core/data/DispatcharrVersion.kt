package tv.receivarr.app.core.data

import tv.receivarr.core.BuildConfig

/**
 * The Dispatcharr releases this build is made for: a series such as "0.35.x" (any patch of it),
 * or one exact version.
 */
object DispatcharrVersion {
    val supported: String = BuildConfig.SUPPORTED_DISPATCHARR

    fun supports(running: String): Boolean =
        if (supported.endsWith(".x")) running.startsWith(supported.removeSuffix("x")) else running == supported
}
