package tv.receivarr.app

import tv.receivarr.app.core.tailnet.Tailnet
import tv.receivarr.app.core.data.CrashReports
import android.os.Build
import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import tv.receivarr.app.core.HasContainer
import tv.receivarr.app.core.appImageLoader

class ReceivarrApp : Application(), SingletonImageLoader.Factory, HasContainer {
    override lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // First, so that a crash while starting is written down too.
        CrashReports.install(filesDir, "Receivarr TV ${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_COMMIT}) · Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
        // Before anything asks the server for something.
        Tailnet.init(this)
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = appImageLoader(context)
}
