package tv.receivarr.app.core.data

import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import tv.receivarr.app.core.tailnet.TailnetState
import tv.receivarr.app.core.tailnet.Tailnet
import tv.receivarr.app.core.net.isHomeHost
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import android.content.Context
import kotlin.coroutines.cancellation.CancellationException
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.net.DispatcharrApi
import tv.receivarr.core.R

/** How long Tailscale is given to connect before its state is said instead. */
private const val TAILSCALE_WAIT_MS = 10_000L

/**
 * [testConnection], said in a toast: what opening the app and Settings' button both do. With
 * Tailscale still on its way (just switched on, or back from signing in) a server that doesn't
 * answer is asked again once it is connected, and if it isn't the toast says so.
 */
suspend fun sayConnection(
    context: Context, container: CoreContainer, servers: Servers, tailscale: StateFlow<TailnetState> = Tailnet.state,
): String {
    fun TailnetState.up() = !on || state == "Running"
    val wasUp = tailscale.value.up()
    var (lines, all) = testConnection(context, container, servers)
    if (!all && !wasUp && withTimeoutOrNull(TAILSCALE_WAIT_MS) { tailscale.first { it.up() } } != null) {
        testConnection(context, container, servers).let { lines = it.first; all = it.second }
    }
    // Only home and tailnet addresses go through Tailscale: others failing is not its doing.
    val home = listOfNotNull(servers.dispatcharr, servers.active).any { url -> url.toHttpUrlOrNull()?.let { isHomeHost(it.host) } == true }
    if (!all && home) {
        when (tailscale.value.takeUnless { it.up() }?.state) {
            "NeedsLogin" -> R.string.tailscale_needs_login
            "NeedsMachineAuth" -> R.string.tailscale_needs_approval
            "Starting", "NoState" -> R.string.tailscale_still_connecting
            else -> null
        }?.let { lines = context.getString(it) }
    }
    if (all) container.toasts.info(R.string.connection_status, lines)
    else container.toasts.unreachable(R.string.connection_status, lines)
    return lines
}

/**
 * Asks each server in use whether it answers, by the way the app reaches it now (Tailscale or not):
 * a line to show, and whether all of them did.
 */
suspend fun testConnection(context: Context, container: CoreContainer, servers: Servers): Pair<String, Boolean> {
    var all = true
    suspend fun line(name: String, ask: suspend () -> Any?): String {
        val there = try {
            ask() != null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        all = all && there
        return "$name: " + context.getString(if (there) R.string.connection_ok else R.string.connection_failed)
    }
    val lines = mutableListOf(line("Dispatcharr") { DispatcharrApi(servers.dispatcharr).version() })
    val companion = servers.companion
    if (companion != null && servers.useCompanion) {
        lines += line(context.getString(R.string.settings_companion_title)) { container.session.companionProvider?.client(companion)?.about() }
    }
    return lines.joinToString("\n") to all
}

/** When an app is started (not each time it is come back to): a brief word on whether the servers answer. */
class OpeningCheck(private val container: CoreContainer) {
    private var checking: Job? = null

    /** From the activity's onCreate, when it has no saved state; [context] is the activity, for its language. */
    fun start(context: Context, scope: CoroutineScope) {
        checking = scope.launch {
            // Nothing to ask before setup, and a list of one's own (Simple mode) is not a server.
            val servers = container.settings.servers.first()?.takeUnless { it.simple } ?: return@launch
            sayConnection(context, container, servers)
        }
    }

    /** From onStop: there is nothing to say to someone who has left. */
    fun stop() {
        checking?.cancel()
    }
}
