package tv.receivarr.mobile

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import tv.receivarr.app.core.HasContainer

/**
 * Tells Android something is playing: the player's card in the notification dropdown and on the
 * lock screen, with play and pause. It runs only while something is being watched.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(this, (application as HasContainer).container.playback.player)
            .setSessionActivity(open)
            .setCallback(PlayPauseOnly)
            .build()
            // No controller connects to us, so the session is handed over here to get its notification.
            .also(::addSession)
        (application as HasContainer).container.playback.onPlayerReplaced = { session?.player = it }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    /** Swiped away from recent apps: nothing keeps playing. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        (application as HasContainer).container.run { playback.stop(); multiview.close() }
        stopSelf()
    }

    override fun onDestroy() {
        (application as HasContainer).container.playback.onPlayerReplaced = null
        session?.release() // the player itself belongs to the app
        session = null
        super.onDestroy()
    }

    /** No seeking from the card: live TV and catch-up are moved in the app. */
    private object PlayPauseOnly : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailablePlayerCommands(
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .removeAll(
                            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                            Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
                            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                        )
                        .build(),
                )
                .build()
    }
}
