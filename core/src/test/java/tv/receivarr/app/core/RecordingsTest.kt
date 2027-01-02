package tv.receivarr.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.receivarr.core.R
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.net.Http
import tv.receivarr.app.support.AppTest

/** The Recordings page's data and actions, and the warning before a recording runs out of streams. */
class RecordingsTest : AppTest() {

    private fun soon(id: Int = 4) = System.currentTimeMillis().let { now ->
        """[{"id":$id,"channelId":"1","title":"Derby","start":${now + 60_000},"end":${now + 3_600_000},"status":"scheduled","mine":true}]"""
    }

    private fun open() {
        signIn()
        waitFor("the session") { app.session.session.value != null }
        await { app.recordings.refresh() }
    }

    @Test fun `the companion's recordings and storage are listed`() {
        server.companionRecordings = soon()
        open()
        val data = app.recordings.data.value
        assertEquals("Derby", data.recordings.single().title)
        assertEquals(10L, data.storage?.limit)
        assertEquals(DvrAccess.MANAGE, app.recordings.access.value)
        // What the player opens: the token goes along as a header.
        await { Http.getText(app.recordings.fileUrl(4)!!) }
        val asked = server.asked("GET", "/rec/4/file").single()
        assertEquals("Bearer session-token", asked.auth)
        assertTrue(asked.query.isNullOrEmpty())
    }

    @Test fun `an account without recording access sees none`() {
        server.sessionDvr = "none"
        server.companionRecordings = soon()
        open()
        assertEquals(DvrAccess.NONE, app.recordings.access.value)
        assertTrue(app.recordings.data.value.recordings.isEmpty())
        assertNull(app.recordings.fileUrl(4))
    }

    @Test fun `Dispatcharr mode asks Dispatcharr, with no storage figure`() {
        signIn(companion = false)
        await { app.recordings.refresh() }
        assertEquals(DvrAccess.MANAGE, app.recordings.access.value)
        assertTrue(app.recordings.data.value.loaded)
        assertNull(app.recordings.data.value.storage)
        assertTrue(server.asked("GET", "/rec/list").isEmpty())
    }

    @Test fun `an action runs, says so and reads the list again`() {
        open()
        val reads = server.asked("GET", "/rec/list").size
        app.recordings.act(R.string.rec_deleted) { it.delete(4) }
        waitFor("the toast") { app.toasts.current.value?.text?.id == R.string.rec_deleted }
        waitFor("a fresh list") { server.asked("GET", "/rec/list").size > reads }
        assertEquals(1, server.asked("DELETE", "/rec/4").size)
    }

    @Test fun `a refusal is told in the viewer's words`() {
        open()
        fun refusal(code: Int): Int? {
            app.toasts.current.value?.let { app.toasts.dismiss(it.id) }
            server.failOnce["/rec/4"] = code
            app.recordings.act { it.delete(4) }
            waitFor("a toast for $code") { app.toasts.current.value != null }
            return app.toasts.current.value?.text?.id
        }
        assertEquals(R.string.rec_storage_full_toast, refusal(507))
        assertEquals(R.string.rec_too_many, refusal(409))
        assertEquals(R.string.rec_no_permission, refusal(403))
        assertEquals(R.string.err_500, refusal(500))
    }

    @Test fun `a session the companion forgot is opened again`() {
        open()
        val sessions = server.asked("POST", "/session").size
        server.failOnce["/rec/4"] = 401
        app.recordings.act(R.string.rec_deleted) { it.delete(4) }
        waitFor { app.toasts.current.value?.text?.id == R.string.rec_deleted }
        assertEquals(sessions + 1, server.asked("POST", "/session").size)
        assertEquals(2, server.asked("DELETE", "/rec/4").size)
    }

    @Test fun `a recording about to start with every stream in use raises a conflict`() {
        server.companionRecordings = soon()
        server.maxConnections = 1
        server.activeConnections = 1
        open()
        app.recordingConflicts.retry()
        waitFor("the conflict") { app.recordingConflicts.conflict.value != null }
        assertEquals(1, app.recordingConflicts.conflict.value?.max)

        app.recordingConflicts.ignore()
        assertNull(app.recordingConflicts.conflict.value)
        app.toasts.dismiss(app.toasts.current.value!!.id) // "still in use" stays over a confirmation
        app.recordingConflicts.retry()
        waitFor("the freed toast") { app.toasts.current.value?.text?.id == R.string.rec_conflict_freed }
        assertNull("not asked about again", app.recordingConflicts.conflict.value)
    }

    @Test fun `cancelling from the conflict deletes the recording`() {
        server.companionRecordings = soon(8)
        server.maxConnections = 1
        server.activeConnections = 1
        open()
        app.recordingConflicts.retry()
        waitFor { app.recordingConflicts.conflict.value != null }
        app.recordingConflicts.cancel()
        waitFor("the delete") { server.asked("DELETE", "/rec/8").isNotEmpty() }
    }
}
