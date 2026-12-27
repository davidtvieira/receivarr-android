package tv.receivarr.companion

import tv.receivarr.app.core.companion.CompanionProvider

/** What an app passes to CoreContainer to have the companion. */
object CompanionServer : CompanionProvider {
    override fun client(url: String) = CompanionApi(url)
}
