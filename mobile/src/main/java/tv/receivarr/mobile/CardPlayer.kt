package tv.receivarr.mobile

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import tv.receivarr.app.core.model.Programme

/** What the player's card says. [about]: its title, second line and picture. */
data class Card(val channelId: String, val programme: Programme?, val about: MediaMetadata)

/**
 * The real player as Android's card shows it: the programme as the thing playing, with its length and how far
 * it is, and previous and next to change channel ([zap]). The stream itself has none of that, and is never
 * touched to say it. Nothing can be dragged here: live TV and catch-up are moved in the app.
 */
@OptIn(UnstableApi::class)
class CardPlayer(player: Player, private val position: () -> Long, private val zap: (Int) -> Unit) : ForwardingSimpleBasePlayer(player) {
    private var card: Card? = null
    private var canZap = false
    private var jumped = false

    fun show(card: Card?, canZap: Boolean) {
        if (card == this.card && canZap == this.canZap) return
        this.card = card
        this.canZap = canZap
        invalidateState()
    }

    /** Whether there is a channel before and after to go to (not with several on screen). */
    fun zapping(on: Boolean) = show(card, on)

    /** The viewer went back or forward: Android counts on by itself, so it has to be told. */
    fun moved() {
        jumped = true
        invalidateState()
        jumped = false
    }

    fun follow(player: Player) = setPlayer(player)

    override fun getState(): State {
        val s = super.getState()
        val c = card ?: return s
        val p = c.programme
        val length = p?.durationMs ?: C.TIME_UNSET
        fun at() = if (p == null) 0L else (position() - p.start).coerceIn(0, length)
        val item = MediaItemData.Builder("${c.channelId} ${p?.start}")
            .setMediaItem(MediaItem.Builder().setMediaId(c.channelId).setMediaMetadata(c.about).build())
            .setMediaMetadata(c.about)
            .setTracks(player.currentTracks)
            .setDurationUs(if (p == null) C.TIME_UNSET else length * 1_000)
            .setIsSeekable(false)
            .setIsDynamic(p == null)
            .build()
        return s.buildUpon()
            .setAvailableCommands(s.availableCommands.buildUpon().removeAll(*SEEKS).apply { if (canZap) addAll(*ZAPS) }.build())
            .setPlaylist(listOf(item))
            .setCurrentMediaItemIndex(0)
            .setContentPositionMs(::at)
            .setContentBufferedPositionMs(::at)
            .setTotalBufferedDurationMs { 0 }
            .apply { if (jumped) setPositionDiscontinuity(Player.DISCONTINUITY_REASON_SEEK, at()) else clearPositionDiscontinuity() }
            .build()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> zap(1)
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> zap(-1)
        }
        return Futures.immediateVoidFuture()
    }

    private companion object {
        val ZAPS = intArrayOf(
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        )
        val SEEKS = ZAPS + intArrayOf(
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
        )
    }
}
