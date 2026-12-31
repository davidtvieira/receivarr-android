package tv.receivarr.mobile

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.util.Rational
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.core.R as CoreR

private const val TOGGLE = "tv.receivarr.mobile.PIP_TOGGLE"
private const val MUTE = "tv.receivarr.mobile.PIP_MUTE"

/**
 * The small window: play or pause, and mute (this app alone, as in the player). Android adds full screen and
 * close; without a list of our own it would also put the player card's previous and next there.
 */
fun pipParams(context: Context, paused: Boolean, muted: Boolean): PictureInPictureParams {
    fun button(what: String, @StringRes name: Int, @DrawableRes icon: Int): RemoteAction {
        val press = PendingIntent.getBroadcast(context, 0, Intent(what).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
        return RemoteAction(Icon.createWithResource(context, icon), context.getString(name), context.getString(name), press)
    }
    return PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).setActions(
        listOf(
            if (paused) button(TOGGLE, CoreR.string.play, R.drawable.ic_pip_play) else button(TOGGLE, CoreR.string.pause, R.drawable.ic_pip_pause),
            if (muted) button(MUTE, CoreR.string.player_unmute, R.drawable.ic_pip_unmute) else button(MUTE, CoreR.string.player_mute, R.drawable.ic_pip_mute),
        ),
    ).build()
}

fun CoreContainer.pipParams(context: Context) = pipParams(context, playback.state.value.paused, playback.muted.value)

/** Listens for those buttons, for as long as the activity lives; returns what ends it. */
fun CoreContainer.listenToPip(context: Context): () -> Unit {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == MUTE) multiview.setMuted(!playback.muted.value) else playback.togglePause()
        }
    }
    val buttons = IntentFilter(TOGGLE).apply { addAction(MUTE) }
    ContextCompat.registerReceiver(context, receiver, buttons, ContextCompat.RECEIVER_NOT_EXPORTED)
    return { context.unregisterReceiver(receiver) }
}
