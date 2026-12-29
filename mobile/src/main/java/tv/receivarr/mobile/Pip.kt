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
import androidx.core.content.ContextCompat
import tv.receivarr.core.R as CoreR

private const val TOGGLE = "tv.receivarr.mobile.PIP_TOGGLE"

/**
 * The small window: play or pause is its one button of ours. Android adds full screen and close; without a
 * list of our own it would also put the player card's previous and next there.
 */
fun pipParams(context: Context, paused: Boolean): PictureInPictureParams {
    val name = context.getString(if (paused) CoreR.string.play else CoreR.string.pause)
    val press = PendingIntent.getBroadcast(context, 0, Intent(TOGGLE).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
    val icon = Icon.createWithResource(context, if (paused) R.drawable.ic_pip_play else R.drawable.ic_pip_pause)
    return PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).setActions(listOf(RemoteAction(icon, name, name, press))).build()
}

/** Listens for that button, for as long as the activity lives; returns what ends it. */
fun listenToPip(context: Context, toggle: () -> Unit): () -> Unit {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = toggle()
    }
    ContextCompat.registerReceiver(context, receiver, IntentFilter(TOGGLE), ContextCompat.RECEIVER_NOT_EXPORTED)
    return { context.unregisterReceiver(receiver) }
}
