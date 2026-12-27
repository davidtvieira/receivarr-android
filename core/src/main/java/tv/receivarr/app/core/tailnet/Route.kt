package tv.receivarr.app.core.tailnet

import tv.receivarr.app.core.net.LocalProxy

/**
 * How home and tailnet addresses are reached while the switch is on: the proxy's port when
 * connected; once signed in, otherwise not at all; before the first sign-in, as usual (0).
 */
internal fun proxyPort(state: String, signedIn: Boolean, port: Int): Int = when {
    state == "Running" && port > 0 -> port
    signedIn -> LocalProxy.BLOCKED
    else -> 0
}
