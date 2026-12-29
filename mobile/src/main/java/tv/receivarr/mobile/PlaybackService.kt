package tv.receivarr.mobile

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import tv.receivarr.app.core.HasContainer
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.Programme
import tv.receivarr.app.core.player.MvLayout
import kotlin.math.abs

/**
 * Tells Android something is playing: the player's card in the notification dropdown and on the
 * lock screen, with the programme, play and pause, and the channels before and after. It runs only
 * while something is being watched.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val container get() = (application as HasContainer).container
    private val scope = MainScope()
    private var session: MediaSession? = null
    private lateinit var card: CardPlayer
    private var artJob: Job? = null
    private var shown: Pair<String, Programme?>? = null
    /** Where the picture is against the clock: a jump in it is the viewer going back or forward. */
    private var lag = 0L

    override fun onCreate() {
        super.onCreate()
        val playback = container.playback
        setMediaNotificationProvider(DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_notification) })
        card = CardPlayer(playback.player, playback::position) { playback.zap(it, skipLocked = true) }
        look()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(this, card)
            .setSessionActivity(open)
            .build()
            // No controller connects to us, so the session is handed over here to get its notification.
            .also(::addSession)
        playback.onPlayerReplaced = { card.follow(it) }
        val clock = flow { while (true) { emit(Unit); delay(LOOK_MS) } }
        scope.launch { combine(playback.state, container.tv.data, container.multiview.state, playback.behind, clock) { _ -> }.collect { look() } }
    }

    /** Puts what is on now on the card. A programme that follows another changes it without touching the stream. */
    private fun look() {
        val state = container.playback.state.value
        val channel = state.channel ?: return
        val at = container.playback.position()
        val programme = container.tv.data.value.onNow(channel, at)
        val canZap = container.multiview.state.value.layout == MvLayout.SINGLE
        val now = channel.id to programme
        if (now != shown) {
            shown = now
            card.show(Card(channel.id, programme, about(channel, programme, null)), canZap)
            artJob?.cancel()
            artJob = scope.launch {
                val art = cardArt(this@PlaybackService, channel, programme) ?: return@launch
                card.show(Card(channel.id, programme, about(channel, programme, art)), canZap)
            }
        } else card.zapping(canZap)
        val behind = System.currentTimeMillis() - at
        // Paused, it falls behind little by little: Android knows it stands still.
        if (abs(behind - lag) > JUMP_MS && !state.paused) card.moved()
        lag = behind
    }

    private fun about(channel: Channel, programme: Programme?, art: ByteArray?) = MediaMetadata.Builder()
        .setTitle(programme?.title ?: channel.name)
        .setArtist(if (programme == null) null else channel.name)
        .apply { if (art != null) setArtworkData(art, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
        .build()

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    /** Swiped away from recent apps: nothing keeps playing. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        container.run { playback.stop(); multiview.close() }
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        container.playback.onPlayerReplaced = null
        session?.release() // the player itself belongs to the app
        session = null
        super.onDestroy()
    }

    private companion object {
        const val LOOK_MS = 5_000L
        const val JUMP_MS = 2_500L
    }
}
