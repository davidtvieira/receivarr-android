package tv.receivarr.app.core.data

import tv.receivarr.core.R
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.model.StreamInfo
import tv.receivarr.app.core.model.ServerConfig
import tv.receivarr.app.core.model.Session
import tv.receivarr.app.core.model.XtreamAccount
import java.io.File
import tv.receivarr.app.core.net.ChannelSource
import tv.receivarr.app.core.companion.CompanionProvider
import tv.receivarr.app.core.companion.CompanionClient
import tv.receivarr.app.core.companion.SessionResult
import tv.receivarr.app.core.net.DispatcharrAccountApi
import tv.receivarr.app.core.net.DispatcharrApi
import tv.receivarr.app.core.net.DispatcharrSession
import tv.receivarr.app.core.net.LoginError
import tv.receivarr.app.core.net.M3uSource
import tv.receivarr.app.core.net.PublicIp
import tv.receivarr.app.core.thumbnail.KeptPictures
import tv.receivarr.app.core.ui.LoadingStep
import tv.receivarr.app.core.net.Http

/** Where the app is in its start-up flow. */
sealed interface Stage {
    data object Starting : Stage
    data object Setup : Stage
    data object SignIn : Stage
    data object Ready : Stage
}

/**
 * Owns the connection to the viewer's servers: Dispatcharr (always, directly), the optional companion
 * server (its session and config), who is signed in, and the background refresh jobs.
 */
class SessionManager(
    /** Null: an app built without the companion module. */
    val companionProvider: CompanionProvider?,
    private val settings: DeviceSettings,
    private val tv: TvRepository,
    private val user: UserRepository,
    private val toasts: Toasts,
    private val scope: CoroutineScope,
    /** Where an M3U playlist's last copy is kept. */
    private val files: File,
    /** Fetches the channel logos while the loading screen is still up. */
    private val preloadLogos: suspend (List<String>, (Float) -> Unit) -> Unit = { _, _ -> },
    /** Saves the guide's programme pictures once the app is open, and again when the guide changes. */
    private val cachePictures: suspend (Set<String>) -> Unit = {},
) {
    private val _stage = MutableStateFlow<Stage>(Stage.Starting)
    val stage: StateFlow<Stage> = _stage.asStateFlow()

    private val _step = MutableStateFlow<LoadingStep?>(null)
    /** What the opening screen says it is doing; null while there is nothing to say. */
    val step: StateFlow<LoadingStep?> = _step.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    /** How far the loading screen is, 0 to 1: a step each for the server, channels and guide, then logo by logo. */
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _config = MutableStateFlow(ServerConfig())
    val config: StateFlow<ServerConfig> = _config.asStateFlow()

    private val _session = MutableStateFlow<Session?>(null)
    /** The companion's session: null without a companion (or switched off), or while Dispatcharr rate-limits logins. */
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _account = MutableStateFlow<XtreamAccount?>(null)
    val account: StateFlow<XtreamAccount?> = _account.asStateFlow()

    private val _publicIp = MutableStateFlow<PublicIp?>(null)
    /** Dispatcharr's public IP (its VPN), asked of Dispatcharr and refreshed every 10 min. */
    val publicIp: StateFlow<PublicIp?> = _publicIp.asStateFlow()

    /** Who the viewer is, read from Dispatcharr directly (the companion's [session] says the same, when there is one). */
    private val _direct = MutableStateFlow<Session?>(null)
    val directSession: StateFlow<Session?> = _direct.asStateFlow()

    private val _passwordsDiffer = MutableStateFlow(false)
    /**
     * The XC password let the viewer in, but Dispatcharr's own login refuses it: no recordings, account
     * details or public IP until both passwords are the same.
     */
    val passwordsDiffer: StateFlow<Boolean> = _passwordsDiffer.asStateFlow()

    private val _passwordWarning = MutableStateFlow(false)
    /** Whether to say so in a dialog: once, after signing in. */
    val passwordWarning: StateFlow<Boolean> = _passwordWarning.asStateFlow()
    fun closePasswordWarning() { _passwordWarning.value = false }

    /** Signed in just now, and Dispatcharr's own login not heard from yet. */
    private var justSignedIn = false
    /** Where channels come from: Dispatcharr, or in Simple mode the viewer's own list. */
    lateinit var source: ChannelSource
        private set
    var companion: CompanionClient? = null
        private set
    var credentials: Credentials? = null
        private set
    var servers: Servers? = null
        private set

    private var jobs: Job? = null
    private var loading: Job? = null

    /** Runs once per process; a recreated activity finds the stage already set. */
    fun start() {
        if (started) return
        started = true
        scope.launch { begin() }
    }

    private var started = false

    private suspend fun begin() {
        // Before the first request.
        Http.agent = settings.agent.first()
        val s = settings.servers.first() ?: return run { _stage.value = Stage.Setup }
        // Saved by a version where the companion stood in for Dispatcharr: Dispatcharr's own address is asked for again.
        if (s.companion != null && s.companion == s.dispatcharr) return openSetup()
        useServers(s)
        settings.encryptOldPassword()
        val c = settings.credentials.first() ?: return run { _stage.value = if (s.simple) Stage.Setup else Stage.SignIn }
        enter(c, atStart = true)
    }

    /** Setup finished: remember both addresses and go on to sign-in. */
    suspend fun saveServers(s: Servers) {
        settings.saveServers(s)
        useServers(s)
        val c = credentials ?: settings.credentials.first()
        if (c != null) enter(c) else _stage.value = Stage.SignIn
    }

    /**
     * Setup's connect: the server (Dispatcharr, or a list of one's own) must answer to the login
     * before anything is saved; throws [LoginError].
     */
    suspend fun addList(s: Servers, c: Credentials) {
        val account = sourceFor(s).login(c)
        jobs?.cancel()
        tv.clear()
        settings.saveServers(s)
        useServers(s)
        _account.value = account
        settings.saveCredentials(c)
        justSignedIn = true
        enter(c)
    }

    /** Counts Setup openings: each one gets a fresh Setup (its mode and address read again). */
    var setupCount = 0
        private set

    /** Where Back from Setup returns to; null when there is nowhere (first run, a removed list). */
    private var setupFrom: Stage? = null
    val canCloseSetup: Boolean get() = setupFrom != null

    fun closeSetup() {
        setupFrom?.let { _stage.value = it }
        setupFrom = null
    }

    fun openSetup(canReturn: Boolean = false) {
        setupFrom = _stage.value.takeIf { canReturn }
        setupCount++
        _stage.value = Stage.Setup
    }

    /** Checks the login against Dispatcharr; throws [LoginError]. */
    suspend fun signIn(c: Credentials) {
        _account.value = source.login(c)
        settings.saveCredentials(c)
        justSignedIn = true
        enter(c)
    }

    fun signOut() = leave(forgetServers = false)

    /** Forgets the servers as well as the login: the app starts over at Setup. Tailscale stays signed in. */
    fun removeConnection() = leave(forgetServers = true)

    private fun leave(forgetServers: Boolean) = scope.launch {
        // The login can turn out wrong while the app is still opening.
        loading?.cancel()
        jobs?.cancel()
        settings.saveCredentials(null)
        settings.forgetSearches()
        credentials = null
        _session.value = null
        _direct.value = null
        _publicIp.value = null
        forgetPasswordCheck()
        tv.setCatchupAllowed(true)
        user.close()
        tv.clear()
        _account.value = null
        // Simple mode has no sign-in of its own: the list is removed, and Setup starts again.
        if (forgetServers || servers?.simple == true) {
            settings.clearServers()
            servers = null
            openSetup()
        } else {
            _stage.value = Stage.SignIn
        }
    }

    /** Switches the companion's extras on or off (it keeps its address); everything is read again. */
    suspend fun useCompanion(on: Boolean) {
        val s = servers ?: return
        if (s.companion == null || s.useCompanion == on) return
        saveServers(s.copy(useCompanion = on))
    }

    private fun useServers(s: Servers) {
        // Another server: what the last one said about the account doesn't hold.
        if (servers?.let { it.dispatcharr != s.dispatcharr || it.source != s.source } == true) {
            _account.value = null
            _publicIp.value = null
            forgetPasswordCheck()
        }
        servers = s
        // Dispatcharr is always asked directly; the companion only for what it adds.
        source = sourceFor(s)
        companion = s.active?.takeUnless { s.simple }?.let { companionProvider?.client(it) }
        if (KeptPictures.where.value.let { it.companion != companion?.baseUrl || it.simple != s.simple }) KeptPictures.where.value = KeptPictures.Where(companion?.baseUrl, simple = s.simple)
        _direct.value = null
        // Without the companion nothing from its session stays behind.
        if (companion == null) _session.value = null
    }

    private fun forgetPasswordCheck() {
        justSignedIn = false
        _passwordsDiffer.value = false
        _passwordWarning.value = false
    }

    private fun sourceFor(s: Servers): ChannelSource =
        if (s.source == Source.M3U) M3uSource(s.dispatcharr, s.guide, File(files, "playlist.m3u")) else DispatcharrApi(s.dispatcharr, provider = s.source == Source.XTREAM)

    private var viewerKey: String? = null
    private var viewerSession: DispatcharrSession? = null

    /** The viewer signed in to Dispatcharr's own API: account details, public IP, stream details. */
    fun viewer(): DispatcharrSession? {
        val s = servers?.takeUnless { it.simple } ?: return null
        val c = credentials ?: return null
        val key = "${s.dispatcharr}|${c.username}|${c.password.hashCode()}"
        if (key != viewerKey) {
            viewerSession = DispatcharrSession(s.dispatcharr, c)
            viewerKey = key
        }
        return viewerSession
    }

    /** Dispatcharr's own details of the source playing on [channelId]; null when unknown or not allowed. */
    suspend fun streamInfo(channelId: String): StreamInfo? = viewer()?.let { DispatcharrAccountApi(it).streamInfo(channelId) }

    /**
     * Loads the app for [c]. It runs on the app's own scope: whoever asked is a screen that the
     * loading screen takes away (Settings' companion switch), and that must not stop it halfway.
     */
    private suspend fun enter(c: Credentials, atStart: Boolean = false) {
        loading?.cancel()
        // Kept before it is waited for, or nothing could stop it.
        val job = scope.launch { load(c, atStart) }
        loading = job
        job.join()
    }

    private suspend fun load(c: Credentials, atStart: Boolean) {
        // Nothing left running for the servers or the mode before this one.
        jobs?.cancel()
        credentials = c
        _progress.value = 0f
        _step.value = null
        _stage.value = Stage.Starting

        tv.loadCache(c.username, servers?.let { "${it.source}|${it.dispatcharr}" }.orEmpty())
        val api = companion
        configRead = false
        // Dispatcharr mode: the defaults, not what a companion said before a mode switch.
        if (api == null) _config.value = ServerConfig()
        // Starting the app with a saved copy opens on it, and the channels and the guide are fetched
        // behind it; signing in or changing mode still loads first. A playlist also needs its
        // own copy: stream addresses come from there.
        val saved = atStart && tv.canOpenFromCache() && (source as? M3uSource)?.openCopy() != false
        // The viewer's own favourites with it: Home would first show itself as if there were none.
        if (saved) user.openSaved(c)

        val work = Job(scope.coroutineContext[Job]).also { jobs = it }
        val session = CompletableDeferred<Unit>()
        val direct = CompletableDeferred<Unit>()
        val connecting = if (saved) scope.launch(work) { connect(c) } else null
        val account = scope.launch(work) { if (_account.value == null) refreshAccount() }
        scope.launch(work) { keepSession(c) { session.complete(Unit) } }
        scope.launch(work) { keepDirect { direct.complete(Unit) } }

        if (saved) {
            _progress.value = 0.5f
            _step.value = LoadingStep.SIGN_IN
        } else firstLoad(c)
        // Who this is and what they may do comes first, or pages (Recordings) would turn up once the app is
        // open. Servers that are slow or away don't keep it closed.
        withTimeoutOrNull(KNOW_LIMIT) {
            connecting?.join()
            account.join()
            session.await()
            if (_session.value == null) direct.await()
            learnAccess()
        }
        _progress.value = 1f
        _stage.value = Stage.Ready

        scope.launch(work) {
            val hours = refreshHours().stateIn(this)
            // Fetches what is past the refresh interval, straight away if it already is.
            launch {
                connecting?.join()
                tv.keepFresh(source, c, { hours.value }) { _config.value }
            }
            launch {
                tv.data.map { it.guide }.distinctUntilChanged()
                    .map { guide -> guide.values.flatMapTo(mutableSetOf()) { list -> list.mapNotNull { it.image } } }
                    .flowOn(Dispatchers.Default)
                    .collectLatest { cachePictures(it) }
            }
            launch { hours.collect { tv.reschedule() } }
            launch {
                connecting?.join()
                retryConfig()
            }
            // Catch-up off for this account: hidden everywhere, as if no channel had it.
            launch {
                combine(_session, _direct) { a, b -> (a ?: b)?.account?.catchup ?: true }
                    .collect { tv.setCatchupAllowed(it) }
            }
        }
    }

    /** What the servers have to say before anything is fetched: version, companion settings, profile. */
    private suspend fun connect(c: Credentials) {
        // A version this build wasn't made for is only warned about.
        if (servers?.simple != true) {
            val running = source.version()
            if (running == null) toasts.error(Toasts.Message.DispatcharrUnreachable)
            else if (!DispatcharrVersion.supports(running)) toasts.error(R.string.setup_unsupported_toast, running, DispatcharrVersion.supported)
        }
        companion?.let { if (!readConfig(it)) toasts.error(Toasts.Message.CompanionUnreachable) }
        user.open(c, companion)
    }

    /** Nothing saved, or a guide that has run out: the loading screen stays until both are in. */
    private suspend fun firstLoad(c: Credentials) {
        _progress.value = 0.1f
        _step.value = LoadingStep.SIGN_IN
        connect(c)
        _progress.value = 0.2f
        _step.value = LoadingStep.CHANNELS
        // A source that fails or never answers doesn't keep the app closed.
        val fetched = withTimeoutOrNull(LOAD_LIMIT) { tv.refreshDue(source, c, refreshHours().first(), _config.value, onStep = { _progress.value = it; _step.value = LoadingStep.GUIDE }) }
        // Then the logos too; slow ones carry on loading once the app is open.
        _progress.value = LOGOS_FROM
        _step.value = LoadingStep.LOGOS
        if (fetched != false) withTimeoutOrNull(LOGO_LIMIT) {
            preloadLogos(tv.data.value.channels.mapNotNull { it.icon }) { _progress.value = LOGOS_FROM + it * (1 - LOGOS_FROM) }
        }
        // A playlist's stream addresses are only known once it has been read.
        (source as? M3uSource)?.let { runCatching { it.login(c) } }
    }

    /** Whether the companion's settings have been read: until then recordings are off. */
    private var configRead = false

    private suspend fun readConfig(api: CompanionClient): Boolean =
        runCatching { api.config() }.onSuccess {
            _config.value = it
            configRead = true
            KeptPictures.where.value = KeptPictures.Where(api.baseUrl, it.thumbnails)
        }.isSuccess

    /** A companion that didn't answer at start-up is asked again, or its extras would stay off until a restart. */
    private suspend fun retryConfig() {
        val api = companion ?: return
        var wait = RETRY_MS
        while (!configRead) {
            delay(wait)
            readConfig(api)
            wait = minOf(wait * 2, 60_000)
        }
    }

    /**
     * The companion forgot this session (it restarted): open a new one now. True when it did.
     */
    suspend fun renewSession(): Boolean {
        val api = companion ?: return false
        val c = credentials ?: return false
        val r = runCatching { api.session(c) }.getOrNull() as? SessionResult.Ok ?: return false
        _session.value = r.session
        return true
    }

    /**
     * How often the channels and the guide are fetched, 0 for the default. Chosen in Settings only in Simple mode, where
     * they come straight from the provider: with Dispatcharr the schedule that counts is set there.
     */
    private fun refreshHours() = settings.refreshHours.map { if (servers?.simple == true) it else 0 }

    /** Settings' "Refresh now": the channels and the guide, and the companion looks for new pictures. */
    fun refreshNow() {
        val api = companion
        val c = credentials
        // One that can't (away, or older) changes nothing for the app.
        if (api != null && c != null) scope.launch { runCatching { api.refresh(c) } }
        tv.refreshNow()
    }

    /** Opens a companion session; while Dispatcharr rate-limits, asks again every 10 s. [answered]: there is one, or there won't be for now. */
    private suspend fun keepSession(c: Credentials, answered: () -> Unit) {
        val api = companion ?: return answered()
        var wait = RETRY_MS
        while (true) {
            when (val r = runCatching { api.session(c) }.getOrNull()) {
                is SessionResult.Ok -> {
                    // The companion may still hold a login from before the password was changed.
                    if (_passwordsDiffer.value) {
                        answered()
                        _passwordsDiffer.first { !it }
                        continue
                    }
                    _session.value = r.session
                    answered()
                    wait = RETRY_MS
                    delay(SESSION_RENEW_MS)
                }
                is SessionResult.RetryLater -> delay(10_000)
                else -> {
                    answered()
                    // While the passwords differ the companion is refused too: not asked until they are the same.
                    if (_passwordsDiffer.value) _passwordsDiffer.first { !it } else delay(wait)
                    wait = minOf(wait * 2, 60_000)
                }
            }
        }
    }

    /** Account details and the public IP, from Dispatcharr; again every 10 min (30 s while it has no IP yet). */
    private suspend fun keepDirect(answered: () -> Unit) {
        while (true) {
            refreshDirect()
            answered()
            // Refused: never again by itself, only by [refreshEverything].
            if (_passwordsDiffer.value) _passwordsDiffer.first { !it }
            delay(if (_publicIp.value != null) 600_000 else 30_000)
        }
    }

    /**
     * Streams this account's live recordings hold that Dispatcharr leaves out of its count (set
     * by the app: see [RecordingsRepository.uncountedStreams]).
     */
    var recordingStreams: () -> Int = { 0 }

    /** Works out what the viewer may do with recordings (set by the app: [RecordingsRepository.updateAccess]). */
    var learnAccess: suspend () -> Unit = {}

    /** Streams in use: Dispatcharr's count plus this account's recordings running now. */
    fun streamsInUse(acc: XtreamAccount): Int = acc.activeConnections + recordingStreams()

    /**
     * Everything the account page shows, asked again now, nothing kept: streams in use, the
     * level, recording access, name, email, subscriptions and public IP from Dispatcharr, and a
     * new companion session when there is one.
     */
    suspend fun refreshEverything() = coroutineScope {
        viewer()?.askAgain()
        launch { refreshAccount() }
        refreshDirect()
        if (!_passwordsDiffer.value) renewSession()
    }

    /** The account page's details and the public IP, asked of Dispatcharr as the viewer. */
    suspend fun refreshDirect() {
        val api = viewer() ?: return
        val answer = runCatching { DispatcharrAccountApi(api).info() }.getOrNull()
        if (viewer() !== api) return // signed out meanwhile
        if (api.refused) {
            _passwordsDiffer.value = true
            if (justSignedIn) _passwordWarning.value = true
            justSignedIn = false
            _session.value = null
            _direct.value = null
            _publicIp.value = null
            return
        }
        val (info, ip) = answer ?: return
        justSignedIn = false
        _passwordsDiffer.value = false
        _direct.value = info
        if (ip != null) _publicIp.value = ip
    }

    /** Streams in use / allowed. Also called every 15 s while something plays. */
    suspend fun refreshAccount(): XtreamAccount? {
        val c = credentials ?: return null
        // Signs out only when Dispatcharr says the login is wrong, never on a cancelled or
        // failed check (opening a channel cancels the previous one's check).
        return try {
            source.login(c).also { _account.value = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: LoginError.WrongLogin) {
            signOut()
            null
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val RETRY_MS = 5_000L
        private const val LOAD_LIMIT = 90_000L
        const val KNOW_LIMIT = 10_000L
        const val LOGO_LIMIT = 30_000L
        const val LOGOS_FROM = 0.7f
        const val SESSION_RENEW_MS = 11 * 3_600_000L // tokens last 12 h
    }
}
