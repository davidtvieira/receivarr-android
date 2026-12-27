package tv.receivarr.app.core.player

import tv.receivarr.core.R
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import tv.receivarr.app.core.data.PictureSize

/** The size the Picture button moves on to. */
fun PictureSize.next() = PictureSize.entries[(ordinal + 1) % PictureSize.entries.size]

/** How the player view shows each picture size. */
val PictureSize.resizeMode: Int
    @androidx.annotation.OptIn(UnstableApi::class)
    get() = when (this) {
        PictureSize.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        PictureSize.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        PictureSize.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

@Composable
fun PictureSize.label() = stringResource(
    when (this) {
        PictureSize.FIT -> R.string.fit
        PictureSize.FILL -> R.string.fill
        PictureSize.STRETCH -> R.string.stretch
    },
)
