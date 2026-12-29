package tv.receivarr.mobile

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import tv.receivarr.app.core.model.Programme

/** The player's card in the notifications: a programme over a live stream that knows nothing of it. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(application = android.app.Application::class)
class CardPlayerTest {
    private class Stream : SimpleBasePlayer(Looper.getMainLooper()) {
        override fun getState(): State = State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setPlaylist(listOf(MediaItemData.Builder("stream").setMediaItem(MediaItem.EMPTY).build()))
            .setPlaybackState(STATE_READY).setPlayWhenReady(true, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST).build()
    }

    private var at = 1_600_000L
    private val zaps = mutableListOf<Int>()
    private val player = CardPlayer(Stream(), { at }) { zaps += it }
    private fun card(p: Programme?) = Card("c", p, MediaMetadata.Builder().setTitle(p?.title ?: "Channel").setArtist("Channel").build())
    private val news = Programme(1_000_000, 2_800_000, "News")

    @Test fun `shows the programme and how far it is`() {
        player.show(card(news), canZap = true)
        assertEquals("News", player.mediaMetadata.title)
        assertEquals("Channel", player.mediaMetadata.artist)
        assertEquals(1_800_000, player.duration)
        assertEquals(600_000, player.currentPosition)
    }

    @Test fun `the next programme takes over without a new stream`() {
        player.show(card(news), canZap = true)
        at = 2_900_000
        player.show(card(Programme(2_800_000, 3_400_000, "Weather")), canZap = true)
        assertEquals("Weather", player.mediaMetadata.title)
        assertEquals(100_000, player.currentPosition)
    }

    @Test fun `previous and next change channel, and nothing can be dragged`() {
        player.show(card(news), canZap = true)
        player.seekToNext()
        player.seekToPrevious()
        assertEquals(listOf(1, -1), zaps)
        assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
        assertTrue(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE))
    }

    @Test fun `no arrows with several channels on screen`() {
        player.show(card(null), canZap = false)
        assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
        assertEquals("Channel", player.mediaMetadata.title)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun `a logo is whole in the middle, on a background it can be seen on`() {
        val logo = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(20, 20, 20)) }
        val card = logoOnCard(logo)
        assertTrue(Color.luminance(card.getPixel(5, 5)) > 0.8f)
        assertTrue(Color.luminance(card.getPixel(card.width / 2, card.height / 2)) < 0.05f)
        // Cut square, as Android does in some places, the logo still has room around it.
        assertTrue(Color.luminance(card.getPixel((card.width - card.height) / 2 + 2, card.height / 2)) > 0.8f)
    }
}
