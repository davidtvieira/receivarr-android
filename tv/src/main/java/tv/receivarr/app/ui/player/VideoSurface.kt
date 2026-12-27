package tv.receivarr.app.ui.player

import tv.receivarr.core.R as CoreR
import android.view.LayoutInflater
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import tv.receivarr.app.BuildConfig
import tv.receivarr.app.R
import tv.receivarr.app.core.data.PictureSize
import tv.receivarr.app.core.player.Multiview
import tv.receivarr.app.core.player.systemProperty
import tv.receivarr.app.ui.theme.Theme

/** A player's surface; the picture-size setting maps to the resize mode. */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoSurface(size: PictureSize, player: Player?, onTop: Boolean = false, texture: Boolean = false, modifier: Modifier = Modifier.fillMaxSize()) {
    // Behind the picture (and before it shows): the theme's ground, white-ish in light mode.
    val bg = Theme.colors.bg.toArgb()
    AndroidView(
        factory = { ctx ->
            // Debug builds: `adb shell setprop debug.receivarr.textureview 1` for emulators that freeze the picture.
            val textureView = texture || (BuildConfig.DEBUG && systemProperty("debug.receivarr.textureview") == "1")
            val view = if (textureView) LayoutInflater.from(ctx).inflate(R.layout.player_texture, null) as PlayerView else PlayerView(ctx)
            view.apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                useController = false
                keepScreenOn = true
                setShutterBackgroundColor(bg)
                setBackgroundColor(bg)
                isFocusable = false
                // A small screen drawn over a full one (Multiview's picture-in-picture).
                if (onTop) (videoSurfaceView as? SurfaceView)?.setZOrderMediaOverlay(true)
            }
        },
        update = {
            // Handed another stream (a swap), the last picture stays until the new one draws, not the shutter.
            if (it.player !== player) {
                it.setKeepContentOnPlayerReset(it.player != null && player != null)
                it.player = player
                it.setKeepContentOnPlayerReset(false)
            }
            it.setShutterBackgroundColor(bg)
            it.setBackgroundColor(bg)
            it.resizeMode = when (size) {
                PictureSize.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                PictureSize.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                PictureSize.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            }
        },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}
