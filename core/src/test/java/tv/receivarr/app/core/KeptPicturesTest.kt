package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.receivarr.app.core.thumbnail.KeptPictures.Where
import tv.receivarr.app.core.thumbnail.KeptPictures.address

/** Where the guide's pictures are asked for: with Dispatcharr, never the guide's own site. */
class KeptPicturesTest {
    private val site = "https://epg.example/a%20b.jpg?x=1&y=2"
    private val companion = "http://10.0.0.1:8998"

    @Test fun `from the companion, also before it has said whether it keeps them`() {
        val kept = "$companion/thumbnail?u=https%3A%2F%2Fepg.example%2Fa%2520b.jpg%3Fx%3D1%26y%3D2"
        assertEquals(kept, address(site, Where(companion, keeps = true)))
        assertEquals(kept, address(site, Where(companion)))
    }

    @Test fun `without a companion, or one that keeps none, there is no picture`() {
        assertNull(address(site, Where()))
        assertNull(address(site, Where(companion, keeps = false)))
    }

    @Test fun `Dispatcharr's own come from it, and in Simple mode from the site`() {
        val own = "http://10.0.0.1:9191/api/vod/vodlogos/1/cache/"
        assertEquals(own, address(own, Where()))
        assertEquals(site, address(site, Where(simple = true)))
    }
}
