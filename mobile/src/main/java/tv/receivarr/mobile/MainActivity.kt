package tv.receivarr.mobile

import tv.receivarr.app.core.data.OpeningCheck
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import tv.receivarr.app.core.data.DeviceSettings
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import tv.receivarr.mobile.ui.followTheme
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.HasContainer
import tv.receivarr.mobile.ui.MobileRoot

class MainActivity : ComponentActivity() {
    private val container: CoreContainer get() = (application as HasContainer).container

    private val opening by lazy { OpeningCheck(container) }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(DeviceSettings.localized(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        followTheme()
        container.session.start()
        // Another language, picked in Settings or on another device: the screen is made again in it.
        val shown = DeviceSettings.languageChoice(this)
        lifecycleScope.launch { container.settings.language.first { it.orEmpty() != shown }; recreate() }
        // Saved state: made again, or brought back, which is not being started.
        if (savedInstanceState == null) opening.start(this, lifecycleScope)
        setContent { MobileRoot(container) }
        lifecycleScope.launch {
            container.playback.state.map { it.channel != null && !it.preview }.distinctUntilChanged().collect(::announce)
        }
        if (container.pipSupported) {
            deafToPip = container.listenToPip(this)
            lifecycleScope.launch {
                combine(container.playback.state.map { it.paused }, container.playback.muted) { paused, muted -> paused to muted }.distinctUntilChanged()
                    .collect { runCatching { setPictureInPictureParams(container.pipParams(this@MainActivity)) } }
            }
        }
    }

    private var deafToPip: () -> Unit = {}

    /** The small window was just left: opened again (then it resumes) or closed (then it stops). */
    private var leftPip = false

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        container.inPip.value = isInPictureInPictureMode
        leftPip = !isInPictureInPictureMode
        // Closed after the app had already stopped.
        if (leftPip && lifecycle.currentState == Lifecycle.State.CREATED) stopPlaying()
    }

    override fun onStart() {
        super.onStart()
        container.tv.setVisible(true)
        container.user.refresh()
        container.playback.backOnScreen()
        container.multiview.resume()
    }

    override fun onResume() {
        super.onResume()
        leftPip = false
    }

    /**
     * Out of sight (Home, another app, the screen locked): what is playing carries on as sound, with
     * its card in the notifications. Paused, or closing the small window, stops it and frees the stream.
     */
    override fun onStop() {
        super.onStop()
        opening.stop()
        if (isInPictureInPictureMode || isChangingConfigurations) return
        container.tv.setVisible(false)
        container.parental.relock()
        val now = container.playback.state.value
        val channel = now.channel
        if (!leftPip && channel != null && !now.preview && !now.paused && !container.parental.needsPin(channel)) {
            container.multiview.suspend()
            container.playback.leaveScreen()
            return
        }
        stopPlaying()
    }

    private fun stopPlaying() {
        container.playback.stop()
        announce(false)
    }

    override fun onDestroy() {
        deafToPip()
        if (!isChangingConfigurations) announce(false)
        super.onDestroy()
    }

    /** Puts the player's card up in Android, or takes it away. */
    private fun announce(playing: Boolean) {
        val service = Intent(this, PlaybackService::class.java)
        // Android refuses to start it from the background: nothing to announce then anyway.
        runCatching { if (playing) startService(service) else stopService(service) }
    }
}
