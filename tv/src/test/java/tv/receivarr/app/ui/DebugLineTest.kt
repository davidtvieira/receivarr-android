package tv.receivarr.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.receivarr.app.ui.player.debugLine

/** The debug builds' line over the player. */
class DebugLineTest {
    @Test fun `it says what auto frame rate did and what the screen shows`() {
        assertEquals(
            "AFR asked 50 Hz  ·  stream 25 fps  ·  video 1920x1080  ·  screen 3840x2160 @ 50 Hz",
            debugLine(true, 25.0, 1920, 1080, 3840, 2160, 50f, 50f),
        )
        assertEquals(
            "AFR off  ·  stream 29.97 fps  ·  video 1280x720  ·  screen 1920x1080 @ 59.94 Hz",
            debugLine(false, 30000.0 / 1001, 1280, 720, 1920, 1080, 59.94f, null),
        )
        assertEquals("AFR on, reading  ·  stream ? fps  ·  video ?  ·  screen 1920x1080 @ 60 Hz", debugLine(true, 0.0, 0, 0, 1920, 1080, 60f, null))
    }
}
