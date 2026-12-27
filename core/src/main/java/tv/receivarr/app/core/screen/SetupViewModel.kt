package tv.receivarr.app.core.screen

import tv.receivarr.app.core.net.isExposedHttp
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tv.receivarr.app.core.data.Source
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.net.LoginError
import tv.receivarr.core.BuildConfig
import tv.receivarr.core.R
import tv.receivarr.app.core.data.DeviceSettings
import tv.receivarr.app.core.data.DispatcharrVersion
import tv.receivarr.app.core.data.Servers
import tv.receivarr.app.core.data.SessionManager
import tv.receivarr.app.core.data.Toasts
import tv.receivarr.app.core.net.DispatcharrApi

/** What kind of server an address is for (their usual ports differ). */
enum class ServerKind { COMPANION, DISPATCHARR }

/** Result of looking at one address. */
sealed interface Check {
    data object Idle : Check
    data object Checking : Check
    data object Invalid : Check
    data object NotFound : Check
    /** Found at [url] (the address as it answered: scheme and port filled in). */
    data class Found(val url: String, val kind: ServerKind, val version: String?) : Check {
        val supported get() = version == null || DispatcharrVersion.supports(version)
        val exposed get() = isExposedHttp(url)
    }
}

/** Setup: the optional way home first, then the server with the login for it (and with Dispatcharr, optionally the companion). */
enum class SetupStep { AWAY, SERVER }

data class SetupState(
    val step: SetupStep = SetupStep.AWAY,
    /** Off: the server is Dispatcharr. On (Simple mode): the viewer's own list. */
    val simple: Boolean = true,
    /** Simple mode's way of adding it: an M3U link, or a provider's Xtream Codes login. */
    val link: Boolean = false,
    val server: String = "",
    val username: String = "",
    val password: String = "",
    val playlist: String = "",
    val guide: String = "",
    val address: String = "",
    val companion: String = "",
    val check: Check = Check.Idle,
    val companionCheck: Check = Check.Idle,
    val saving: Boolean = false,
)

/** Something found would send the password readable: it takes a second press to go on. */
val SetupState.exposed: Boolean
    get() = (check as? Check.Found)?.exposed == true || (companionCheck as? Check.Found)?.exposed == true

/**
 * The addresses to try for what was typed: as written when it has a scheme and a port;
 * otherwise http (then https), on the port given or on [mode]'s usual one. Null when it can't
 * be an address.
 */
fun candidates(input: String, mode: ServerKind): List<String>? {
    var t = input.trim().replace(" ", "").trimEnd('/')
    if (t.isEmpty()) return null
    val scheme = Regex("^(https?)://", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)?.lowercase()
    if (scheme != null) t = t.substringAfter("://")
    // Only host[:port]: a path someone pasted (…/api, …/login) is dropped.
    t = t.substringBefore('/')
    val host = t.substringBeforeLast(':').takeIf { ':' in t } ?: t
    val port = t.substringAfterLast(':', "").takeIf { ':' in t }
    if (host.isEmpty() || !Regex("^[A-Za-z0-9.\\-\\[\\]]+$").matches(host)) return null
    if (port != null && port.toIntOrNull()?.let { it in 1..65535 } != true) return null
    val schemes = scheme?.let { listOf(it) } ?: listOf("http", "https")
    val usual = if (mode == ServerKind.COMPANION) COMPANION_PORT else DISPATCHARR_PORT
    val ports = port?.let { listOf(":$it") } ?: listOf(":$usual", "")
    return schemes.flatMap { s -> ports.map { p -> "$s://$host$p" } }
}

/** Whether Simple mode's fields are filled enough to try. */
val SetupState.canAdd: Boolean
    get() = if (link) playlist.isNotBlank() else server.isNotBlank() && username.isNotBlank() && password.isNotEmpty()

/** Whether the form is filled enough to connect. */
val SetupState.canConnect: Boolean
    get() = if (simple) canAdd else address.isNotBlank() && username.isNotBlank() && password.isNotEmpty()

/** Whether this step's button does anything yet. */
val SetupState.canGoOn: Boolean
    get() = step == SetupStep.AWAY || canConnect

/** "host:port" typed without a scheme means http. */
private fun web(address: String): HttpUrl? {
    val t = address.trim()
    return (if ("://" in t) t else "http://$t").toHttpUrlOrNull()
}

/**
 * What Simple mode's fields add: the servers to save and the login to use; null when an address
 * isn't one. An M3U link of an Xtream Codes provider (…/get.php?username=&password=) is added as
 * that login, which also brings the stream limit, the expiry and catch-up.
 */
fun listOf(s: SetupState): Pair<Servers, Credentials>? {
    if (!s.link) {
        val server = web(s.server) ?: return null
        return Servers(server.base(), null, source = Source.XTREAM) to Credentials(s.username.trim(), s.password)
    }
    val link = web(s.playlist) ?: return null
    val user = link.queryParameter("username")
    val pass = link.queryParameter("password")
    if (link.pathSegments.last() == "get.php" && !user.isNullOrEmpty() && !pass.isNullOrEmpty()) {
        return Servers(link.base(), null, source = Source.XTREAM) to Credentials(user, pass)
    }
    val guide = s.guide.takeIf { it.isNotBlank() }?.let { web(it)?.toString() ?: return null }
    return Servers(link.toString(), null, source = Source.M3U, guide = guide) to Credentials(user ?: link.host, "")
}

/** The address up to the last folder of its path: where player_api.php sits. */
private fun HttpUrl.base(): String {
    val folder = if (pathSegments.last().endsWith(".php")) pathSegments.dropLast(1) else pathSegments
    val path = folder.filter { it.isNotEmpty() }.joinToString("") { "/$it" }
    val port = if (port == HttpUrl.defaultPort(scheme)) "" else ":$port"
    return "$scheme://$host$port$path"
}

const val COMPANION_PORT = 8998
const val DISPATCHARR_PORT = 9191

/** Setup: connects and signs in, in one step. */
class SetupViewModel(
    private val settings: DeviceSettings,
    private val session: SessionManager,
    private val toasts: Toasts,
) : ViewModel() {
    private val _state = MutableStateFlow(SetupState())
    val state = _state.asStateFlow()
    private var job: Job? = null
    /** Setup opened from sign-in can be left again. */
    val canClose: Boolean get() = session.canCloseSetup
    fun close() = session.closeSetup()

    init {
        viewModelScope.launch {
            val s = settings.servers.first()?.takeUnless { it.simple } ?: return@launch
            _state.update { it.copy(simple = false, address = s.dispatcharr.takeIf { a -> a != s.companion }.orEmpty(), companion = s.companion.orEmpty()) }
        }
    }

    /** Typed: back to "check the connection" (a change needs checking again). */
    fun setAddress(v: String) {
        job?.cancel()
        _state.update { it.copy(address = v, check = Check.Idle) }
    }

    fun setSimple(on: Boolean) {
        job?.cancel()
        // One address field to the viewer: what was typed stays when the switch is turned.
        _state.update {
            it.copy(
                simple = on, check = Check.Idle, companionCheck = Check.Idle,
                server = if (on) it.server.ifBlank { it.address } else it.server,
                address = if (on) it.address else it.address.ifBlank { it.server },
            )
        }
    }

    fun setLink(on: Boolean) = _state.update { it.copy(link = on) }
    fun setServer(v: String) = _state.update { it.copy(server = v.replace("\n", "")) }
    fun setUsername(v: String) = _state.update { it.copy(username = v.replace("\n", "")) }
    fun setPassword(v: String) = _state.update { it.copy(password = v.replace("\n", "")) }
    fun setPlaylist(v: String) = _state.update { it.copy(playlist = v.replace("\n", "")) }
    fun setGuide(v: String) = _state.update { it.copy(guide = v.replace("\n", "")) }

    /** Simple mode's "Add": the list has to answer before it is kept. */
    private fun addList() {
        val s = _state.value
        if (!s.canAdd || s.saving) return
        val (servers, login) = listOf(s) ?: run { toasts.error(R.string.setup_list_invalid); return }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                session.addList(servers, login)
            } catch (e: LoginError) {
                toasts.error(if (e == LoginError.Unreachable) R.string.setup_list_fail else R.string.err_wrong_login)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                toasts.error(R.string.setup_list_fail)
            } finally {
                _state.update { it.copy(saving = false) }
            }
        }
    }

    fun setCompanion(v: String) {
        job?.cancel()
        _state.update { it.copy(companion = v, companionCheck = Check.Idle) }
    }

    /** Looks at both addresses; says how it went in a toast, and the fields' edges show it too. */
    fun check(then: () -> Unit = {}) {
        val s = _state.value
        if (s.address.isBlank() || s.check == Check.Checking) return
        job?.cancel()
        val tries = candidates(s.address, ServerKind.DISPATCHARR)
        val companionTries = s.companion.takeIf { it.isNotBlank() }?.let { candidates(it, ServerKind.COMPANION) }
        if (tries == null || (s.companion.isNotBlank() && companionTries == null)) {
            _state.update { it.copy(check = if (tries == null) Check.Invalid else it.check, companionCheck = if (companionTries == null && it.companion.isNotBlank()) Check.Invalid else Check.Idle) }
            toasts.error(R.string.setup_invalid)
            return
        }
        job = viewModelScope.launch {
            _state.update { it.copy(check = Check.Checking, companionCheck = Check.Idle) }
            val dispatcharr = detect(tries, ServerKind.DISPATCHARR)
            val companion = if (companionTries == null || dispatcharr !is Check.Found) Check.Idle else detect(companionTries, ServerKind.COMPANION)
            _state.update { it.copy(check = dispatcharr, companionCheck = companion) }
            when {
                dispatcharr !is Check.Found -> toasts.error(R.string.setup_dispatcharr_fail)
                companion == Check.NotFound -> toasts.error(R.string.setup_companion_fail)
                else -> {
                    // Go straight on (no separate "connect" step), unless the password would
                    // travel readable: then the warning shows and Connect is pressed again.
                    // An untested version is only warned about.
                    if (!dispatcharr.supported) toasts.error(R.string.setup_unsupported_toast, dispatcharr.version ?: "?", DispatcharrVersion.supported)
                    val exposed = dispatcharr.exposed || (companion as? Check.Found)?.exposed == true
                    if (!exposed) then()
                }
            }
        }
    }

    /**
     * The first of [tries] where this kind of server answers (only that kind is asked). All are asked
     * at once, so a wrong address takes one timeout and not one each.
     */
    private suspend fun detect(tries: List<String>, kind: ServerKind): Check = coroutineScope {
        val asked = tries.map { url -> async { probe(url, kind) } }
        var found: Check.Found? = null
        for (a in asked) {
            found = a.await()
            if (found != null) break
        }
        asked.forEach { it.cancel() }
        found ?: Check.NotFound
    }

    private suspend fun probe(url: String, kind: ServerKind): Check.Found? = try {
        when (kind) {
            ServerKind.COMPANION -> session.companionProvider?.client(url)?.about()?.let { Check.Found(url, kind, it.dispatcharr) }
            ServerKind.DISPATCHARR -> DispatcharrApi(url).version()?.let { Check.Found(url, kind, it) }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** The step's button (or Enter): on to the next one, or at the last, connect. */
    fun next() {
        val s = _state.value
        if (!s.canGoOn) return
        if (s.step == SetupStep.AWAY) go(SetupStep.SERVER) else connect()
    }

    /** False at the first step: there is nowhere in Setup to go back to. */
    fun back(): Boolean {
        if (_state.value.step == SetupStep.AWAY) return false
        job?.cancel()
        go(SetupStep.AWAY)
        return true
    }

    private fun go(step: SetupStep) = _state.update { it.copy(step = step, check = if (it.check == Check.Checking) Check.Idle else it.check) }

    /** Connects with what the form holds. */
    fun connect() = if (_state.value.simple) addList() else submit()

    /** Dispatcharr: finds the servers, then signs in; nothing is saved unless the login is accepted. */
    private fun submit() {
        val s = _state.value
        if (!s.canConnect || s.saving) return
        val dispatcharr = s.check as? Check.Found
        val companion = s.companionCheck as? Check.Found
        // Found already (the warning about plain HTTP was shown): go on. Otherwise look first.
        if (dispatcharr == null || (s.companion.isNotBlank() && companion == null)) return check { submit() }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                // A new companion address starts on; the saved one keeps its switch as it is now.
                val saved = session.servers
                val on = companion != null && (saved?.companion != companion.url || saved.useCompanion)
                session.addList(Servers(dispatcharr.url, companion?.url, useCompanion = on), Credentials(s.username.trim(), s.password))
            } catch (e: LoginError) {
                toasts.error(e.message())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                toasts.error(R.string.err_unreachable)
            } finally {
                _state.update { it.copy(saving = false) }
            }
        }
    }
}
