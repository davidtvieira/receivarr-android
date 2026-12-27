package tv.receivarr.mobile

import tv.receivarr.app.core.data.CrashReports
import android.os.Build
import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import tv.receivarr.companion.CompanionServer
import tv.receivarr.app.core.tailnet.Tailnet
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.HasContainer
import tv.receivarr.app.core.appImageLoader

class MobileApp : Application(), SingletonImageLoader.Factory, HasContainer {
    override lateinit var container: CoreContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // First, so that a crash while starting is written down too.
        CrashReports.install(filesDir, "Receivarr phone ${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_COMMIT}) · Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
        // Before anything asks the server for something.
        Tailnet.init(this)
        container = CoreContainer(this, BuildConfig.VERSION_NAME, "receivarr-mobile", splitAccessUnits = false, companion = CompanionServer)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = appImageLoader(context)
}
