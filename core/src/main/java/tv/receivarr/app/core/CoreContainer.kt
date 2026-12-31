package tv.receivarr.app.core

import tv.receivarr.app.core.data.missingCategories
import tv.receivarr.app.core.data.categoryCounts
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import tv.receivarr.app.core.screen.SettingsDraft
import tv.receivarr.core.R
import tv.receivarr.app.core.data.CrashReports
import kotlinx.coroutines.flow.combine
import android.net.Uri
import tv.receivarr.app.core.data.VideoDecoder
import android.content.Context
import tv.receivarr.app.core.companion.CompanionProvider
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tv.receivarr.app.core.data.BrowseFilter
import tv.receivarr.app.core.data.BufferSize
import tv.receivarr.app.core.data.DeviceSettings
import tv.receivarr.app.core.data.Parental
import tv.receivarr.app.core.data.RecordingConflicts
import tv.receivarr.app.core.data.RecordingsRepository
import tv.receivarr.app.core.data.SessionManager
import tv.receivarr.app.core.data.Toasts
import tv.receivarr.app.core.data.TvRepository
import tv.receivarr.app.core.data.Updates
import tv.receivarr.app.core.data.WhatsNew
import tv.receivarr.app.core.net.Http
import tv.receivarr.app.core.data.UserRepository
import tv.receivarr.app.core.data.UserStore
import tv.receivarr.app.core.player.Multiview
import tv.receivarr.app.core.player.PlaybackManager
import tv.receivarr.app.core.player.PlayerFactory
import tv.receivarr.app.core.thumbnail.Thumbnails

/**
 * Manual dependency container, one instance per process: everything behind the screens, the same
 * for the TV and the phone app. [appVersion] and [apkName] say what to update and to what (the
 * release asset named "[apkName]-<version>.apk").
 */
open class CoreContainer(
    context: Context,
    appVersion: String,
    apkName: String,
    /** Lets go of pictures in memory once the guide's refresh has fetched the logos again; an app with more to forget passes its own. */
    refreshImages: (Context) -> Unit = ::clearImages,
    /** See [PlayerFactory]: off on phones. */
    splitAccessUnits: Boolean = true,
    /** The companion, when the app is built with its module. */
    companion: CompanionProvider? = null,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = DeviceSettings(context)
    val toasts = Toasts()
    val tv: TvRepository = TvRepository(context) {
        refetchImages(context, tv.data.value.channels.mapNotNull { it.icon })
        refreshImages(context)
    }
    val user = UserRepository(UserStore(context), settings, scope)
    val session = SessionManager(
        companion, settings, tv, user, toasts, scope, context.filesDir,
        preloadLogos = { urls, onProgress -> preloadImages(context, urls, onProgress = onProgress) },
        cachePictures = { cacheProgrammeImages(context, it) },
    )
    val browse = BrowseFilter()
    val parental = Parental(settings, scope)
    /** The buffer setting, read when a player is built (a change rebuilds the main one). */
    val bufferSize = settings.bufferSize.stateIn(scope, SharingStarted.Eagerly, BufferSize.AUTO)
    val videoDecoder = settings.videoDecoder.stateIn(scope, SharingStarted.Eagerly, VideoDecoder.HARDWARE)
    val localRewind = settings.localRewindSec.stateIn(scope, SharingStarted.Eagerly, 0)
    private val players = PlayerFactory(
        context, { videoDecoder.value == VideoDecoder.SOFTWARE }, splitAccessUnits,
        startBuffer = { bufferSize.value.startMs ?: session.config.value.startBufferMs },
        localRewind = { localRewind.value },
    )
    val playback = PlaybackManager(context, session, tv, user, toasts, scope, parental, players)

    /** Picture-in-picture: whether this TV can, the setting, and whether it's on now. */
    val pipSupported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    val pipEnabled = settings.pip.stateIn(scope, SharingStarted.Eagerly, true)
    val inPip = MutableStateFlow(false)

    init {
        Http.version = appVersion
        scope.launch { settings.agent.collect { Http.agent = it } }
        scope.launch { settings.stretchPictures.collect { Thumbnails.stretch.value = it } }
        scope.launch { bufferSize.drop(1).collect { playback.rebuildPlayer() } }
        scope.launch { videoDecoder.drop(1).collect { playback.rebuildPlayer() } }
        scope.launch { localRewind.drop(1).collect { playback.localRewindChanged() } }
        // What a crash report must never show.
        scope.launch {
            combine(settings.credentials, settings.servers) { c, s ->
                listOfNotNull(c?.username, c?.password) + listOfNotNull(s?.dispatcharr, s?.companion, s?.guide).mapNotNull { Uri.parse(it).host }
            }.collect { CrashReports.secrets = it }
        }
        if (CrashReports.takeNew(context.filesDir)) toasts.error(R.string.crash_notice)
    }
    val multiview = Multiview(playback, session, parental, toasts, scope)
    val recordings = RecordingsRepository(session, toasts, scope).also {
        it.start()
        // Live recordings take one of the account's streams too.
        session.recordingStreams = it::uncountedStreams
        session.learnAccess = it::updateAccess
    }
    val recordingConflicts = RecordingConflicts(session, recordings, playback, toasts, scope).also { it.start() }
    /** In or out of the favourites, and says so. */
    fun toggleFavourite(channelId: String) = toasts.info(if (user.toggleFavourite(channelId)) R.string.fav_added else R.string.fav_removed)

    /** Settings: what was picked is saved, and says so. */
    suspend fun save(draft: SettingsDraft) {
        draft.save()
        toasts.info(R.string.settings_saved)
    }

    fun clearHistory() {
        user.clearHistory()
        toasts.info(R.string.history_cleared)
    }

    /** The favourite categories the guide has nothing of now. Reads the whole guide: not on the main thread. */
    val unusedCategories = combine(user.data.map { it.profile.favCats }.distinctUntilChanged(), tv.data.map { it.guide }.distinctUntilChanged()) { picked, guide ->
        if (picked.isEmpty()) emptyList()
        else missingCategories(picked, categoryCounts(guide.values.asSequence().flatten()).map { it.first }).toList()
    }.flowOn(Dispatchers.Default)

    /** Settings: [unused] leave the favourites, the others stay as they are. */
    fun clearCategories(unused: List<String>) {
        user.setFavouriteCategories(user.profile.favCats - unused.toSet())
        toasts.info(R.string.unused_cats_cleared)
    }

    val whatsNew = WhatsNew(context, settings, scope).also { it.start() }
    val updates = Updates(context, session, toasts, scope, appVersion, apkName).also { it.start() }
}

/** The application object of each app: how shared code and tests reach its container. */
interface HasContainer {
    val container: CoreContainer
}
