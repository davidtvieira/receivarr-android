package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.core.player.PictureReturn
import tv.receivarr.app.core.player.PictureReturn.Step

/** Back in the app after looking at something else, with a channel playing. */
class PictureReturnTest {
    private fun PictureReturn.wait(ms: Long, shown: Int, playing: Boolean = true): Step {
        repeat((ms / 100).toInt() - 1) { assertEquals(Step.WAIT, look(shown, playing, 100)) }
        return look(shown, playing, 100)
    }

    @Test fun `a picture that kept going is there with the next one shown`() {
        val back = PictureReturn(before = 500)
        assertEquals(Step.WAIT, back.look(500, true, 100))
        assertEquals(Step.THERE, back.look(503, true, 100))
    }

    @Test fun `a decoder that starts anew counts from nothing`() {
        val back = PictureReturn(before = 500)
        assertEquals(Step.WAIT, back.look(0, true, 100))
        assertEquals(Step.THERE, back.look(1, true, 100))
    }

    @Test fun `sound without a picture opens the stream again, once`() {
        val back = PictureReturn(before = 0)
        assertEquals(Step.RESTART, back.wait(5_000, shown = 0))
        assertEquals(Step.WAIT, back.wait(20_000, shown = 0))
        assertEquals(Step.THERE, back.look(1, true, 100))
    }

    @Test fun `a stream still loading is left alone`() {
        val back = PictureReturn(before = 0)
        assertEquals(Step.WAIT, back.wait(20_000, shown = 0, playing = false))
    }
}
