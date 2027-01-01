package tv.receivarr.app.core.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.app.core.model.Channel

class OnScreenTest {
    private fun channel(id: String) = Channel(id, "Channel $id", num = 1, archiveDays = 0, groupId = "1", icon = null, epgId = null)
    private val one = channel("1")
    private val alone = MultiviewState()

    @Test fun `a channel is on live when played live, not when replaying, rewound or previewed`() {
        assertTrue(isOnLive(one, PlaybackState(one), alone))
        assertFalse(isOnLive(one, PlaybackState(), alone))
        assertFalse(isOnLive(one, PlaybackState(channel("2")), alone))
        assertFalse(isOnLive(one, PlaybackState(one, replayFrom = 5), alone))
        assertFalse(isOnLive(one, PlaybackState(one, replayFrom = 5, rewound = true), alone))
        assertFalse(isOnLive(one, PlaybackState(one, preview = true), alone))
    }

    @Test fun `or on any of Multiview's screens`() =
        assertTrue(isOnLive(one, PlaybackState(channel("2")), MultiviewState(extras = listOf(null, one))))
}
