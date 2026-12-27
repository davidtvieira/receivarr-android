package tv.receivarr.app

import tv.receivarr.app.core.data.OpeningCheck
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.app.PictureInPictureParams
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import tv.receivarr.app.core.data.DeviceSettings
import tv.receivarr.app.ui.AppRoot
import tv.receivarr.app.ui.theme.TvScale
import tv.receivarr.app.core.ui.AppMotion
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /** The language picked in Settings; otherwise the TV's own. */
    override fun attachBaseContext(base: Context) = super.attachBaseContext(DeviceSettings.localized(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as ReceivarrApp).container
        container.session.start()
        // Another language, picked in Settings or on another device: the screen is made again in it.
        val shown = DeviceSettings.languageChoice(this)
        lifecycleScope.launch { container.settings.language.first { it.orEmpty() != shown }; recreate() }
        // Saved state: made again, or brought back, which is not being started.
        if (savedInstanceState == null) opening.start(this, lifecycleScope)
        // Our own recomposer, carrying AppMotion: the Animations setting reaches every animation.
        val recomposer = Recomposer(AndroidUiDispatcher.CurrentThread + AppMotion)
        lifecycleScope.launch(AndroidUiDispatcher.CurrentThread + AppMotion) { recomposer.runRecomposeAndApplyChanges() }
        setContent(parent = recomposer) { TvScale { AppRoot() } }
    }

    private val container get() = (application as ReceivarrApp).container

    private val opening by lazy { OpeningCheck(container) }

    /** Something is being watched (not Home's preview): worth keeping in a small window. */
    private fun watching(): Boolean = container.playback.state.value.let { it.channel != null && !it.preview }

    /** Picture-in-picture, where the TV supports it: the video goes on in a corner window. */
    private fun enterPip() {
        if (!container.pipSupported || !watching()) return
        runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
        }
    }

    /** Home (or another app) while watching: into picture-in-picture when that's on in Settings. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (container.pipEnabled.value) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        container.inPip.value = isInPictureInPictureMode
    }

    override fun onStart() {
        super.onStart()
        container.tv.setVisible(true)
        container.user.refresh()
    }

    override fun onStop() {
        super.onStop()
        opening.stop()
        // In a picture-in-picture window the video goes on. Otherwise leaving the app (Home,
        // another app, closing the small window) stops the stream, which holds an account slot,
        // and locks the parental-locked channels again.
        if (isInPictureInPictureMode) return
        container.tv.setVisible(false)
        container.playback.stop()
        container.parental.relock()
    }
}
