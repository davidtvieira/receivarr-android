package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.receivarr.app.core.companion.CompanionProvider
import tv.receivarr.app.support.AppTest

/** An app built without the companion module still works, a saved companion address or not. */
class NoCompanionTest : AppTest() {
    override val companionProvider: CompanionProvider? = null

    @Test fun `channels load from Dispatcharr and the companion is left alone`() {
        signIn(companion = true)
        assertNull(app.session.companion)
        assertNull(app.session.session.value)
        assertEquals(server.url, app.session.servers?.companion)
        listOf("/about.json", "/config.json", "/session", "/profile").forEach { path ->
            assertEquals(path, 0, server.requests.count { it.path == path })
        }
    }
}
