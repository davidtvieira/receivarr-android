package tv.receivarr.app

import tv.receivarr.app.ui.components.forgetImages
import android.content.Context
import kotlinx.coroutines.launch
import tv.receivarr.companion.CompanionServer
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.ui.AppMotion

/** The shared container, plus what only the TV has: the Animations setting. Built in [ReceivarrApp]. */
class AppContainer(context: Context) : CoreContainer(context, BuildConfig.VERSION_NAME, "receivarr-tv", refreshImages = ::forgetImages, companion = CompanionServer) {
    init {
        // Still until the setting has been read, or the start-up screen would move with it off.
        AppMotion.scaleFactor = 0f
        scope.launch { settings.animations.collect { AppMotion.scaleFactor = if (it) 1f else 0f } }
    }
}
