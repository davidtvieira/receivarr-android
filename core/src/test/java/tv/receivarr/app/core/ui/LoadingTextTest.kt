package tv.receivarr.app.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tv.receivarr.app.core.tailnet.TailnetState

class LoadingTextTest {
    @Test fun `Tailscale is named only while it is what is waited for`() {
        assertEquals(LoadingStep.TAILSCALE, LoadingStep.SIGN_IN.with(TailnetState(on = true, state = "Starting")))
        assertEquals(LoadingStep.SIGN_IN, LoadingStep.SIGN_IN.with(TailnetState(on = true, state = "Running")))
        assertEquals(LoadingStep.SIGN_IN, LoadingStep.SIGN_IN.with(TailnetState()))
        assertEquals(LoadingStep.GUIDE, LoadingStep.GUIDE.with(TailnetState(on = true, state = "Starting")))
        assertNull(null.with(TailnetState()))
    }
}
