package tv.receivarr.app.core.data

import kotlin.coroutines.cancellation.CancellationException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import tv.receivarr.core.BuildConfig
import tv.receivarr.core.R
import tv.receivarr.app.core.net.Http
import tv.receivarr.app.core.net.await
import tv.receivarr.app.core.net.long
import tv.receivarr.app.core.net.obj
import tv.receivarr.app.core.net.objects
import tv.receivarr.app.core.net.str

/** A newer version of this app: [id] tells offers apart, [apk] is where to download it. */
data class AppUpdate(val id: String, val apk: String)

/** What asking for a newer version found; [OFF]: this build has nowhere to ask. */
enum class UpdateCheck { NEWER, CURRENT, FAILED, OFF }

/** Whether version [latest] ("v1.2.0") is after [current] ("1.1.3"). */
fun isNewerVersion(latest: String, current: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val a = parts(latest)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}

/** The same for dev builds ("0.1.3-dev.9"): of one version, the one with more commits is newer. */
fun isNewerDevBuild(latest: String, current: String): Boolean {
    fun build(v: String) = v.substringAfter("-dev.", "").toIntOrNull() ?: 0
    return isNewerVersion(latest, current) || (!isNewerVersion(current, latest) && build(latest) > build(current))
}

/**
 * New versions of this app, checked at start and every few hours: the latest release of [repo] on
 * GitHub, or for Receivarr Dev the newest dev build. [install] downloads it and hands it to
 * the system installer, which only accepts an APK signed with the same key as this one.
 */
class Updates(
    private val context: Context,
    private val session: SessionManager,
    private val toasts: Toasts,
    private val scope: CoroutineScope,
    val version: String,
    /** This app's file among a release's: "[apkName]-1.2.0.apk", or the smaller one for [abi] only. */
    private val apkName: String,
    /** "owner/name"; empty: no GitHub check. Never for debug or local builds: a release would install beside them. */
    private val repo: String = if (BuildConfig.DEBUG || context.packageName.endsWith(".local")) "" else BuildConfig.UPDATE_REPO,
    private val github: String = "https://api.github.com",
    /** The device's own processor, as in "receivarr-arm64-v8a-tv-1.2.0.apk". */
    private val abi: String = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
    /** The most an APK may take, in bytes: today's are under 50 MB. */
    private val largest: Long = 300_000_000,
    /** Receivarr Dev: offered dev builds only, as a release would install beside it. The published app never sees those. */
    private val dev: Boolean = context.packageName.endsWith(".dev"),
) {
    private val _available = MutableStateFlow<AppUpdate?>(null)
    val available: StateFlow<AppUpdate?> = _available.asStateFlow()

    /** The offer the viewer said "Not now" to; asking again in Settings brings it back. */
    private val _dismissed = MutableStateFlow<String?>(null)
    val dismissed: StateFlow<String?> = _dismissed.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    private var downloading = false

    private val installedAt: Long
        get() = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime

    fun start() {
        // Restarts with each session: the companion address is known only once signed in.
        scope.launch {
            session.session.collectLatest {
                while (true) {
                    check()
                    delay(CHECK_EVERY_MS)
                }
            }
        }
    }

    suspend fun check() {
        _available.value = runCatching { fromGitHub() }.getOrNull()
    }

    fun dismiss(id: String) {
        _dismissed.value = id
    }

    /** Settings' "Check for updates": a newer one is offered again, anything else is said. */
    fun checkNow() {
        if (_checking.value) return
        _checking.value = true
        scope.launch {
            when (look()) {
                UpdateCheck.NEWER -> {}
                UpdateCheck.CURRENT -> toasts.info(R.string.update_none)
                UpdateCheck.FAILED -> toasts.error(R.string.update_check_failed)
                UpdateCheck.OFF -> toasts.info(R.string.update_off)
            }
            _checking.value = false
        }
    }

    suspend fun look(): UpdateCheck {
        if (repo.isEmpty()) return UpdateCheck.OFF
        val found = try {
            fromGitHub()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return UpdateCheck.FAILED
        }
        _available.value = found
        _dismissed.value = null
        return if (found != null) UpdateCheck.NEWER else UpdateCheck.CURRENT
    }

    private suspend fun fromGitHub(): AppUpdate? {
        if (repo.isEmpty()) return null
        val release = Http.getJson("$github/repos/$repo/releases/${if (dev) "tags/dev" else "latest"}", client = Http.quick).obj() ?: return null
        // The dev builds share one tag: theirs is in the release's name, "Receivarr 0.1.3-dev.9".
        val newest = if (dev) release.str("name")?.substringAfterLast(' ')?.takeIf { isNewerDevBuild(it, version) }
        else release.str("tag_name")?.takeIf { isNewerVersion(it, version) }
        if (newest == null) return null
        val apks = release["assets"].objects().mapNotNull { it.str("browser_download_url") }.filter { it.endsWith(".apk") }
        fun named(name: String) = apks.firstOrNull { it.substringAfterLast('/').startsWith("$name-") }
        val apk = named(apkName.replaceFirst("-", "-$abi-")) ?: named(apkName)
        return apk?.let { AppUpdate(newest, it) }
    }

    fun install() {
        val update = _available.value ?: return
        if (downloading) return
        downloading = true
        scope.launch {
            try {
                // A dev build is taken away when the next one comes, which can be after this one was offered.
                val now = if (dev) runCatching { fromGitHub() }.getOrNull() ?: update else update
                val file = withContext(Dispatchers.IO) { download(now.apk) }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: Exception) {
                Log.w(TAG, "update failed", e)
                toasts.error(R.string.update_failed)
            } finally {
                downloading = false
            }
        }
    }

    private suspend fun download(url: String): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "receivarr.apk")
        Http.client.newCall(Request.Builder().url(url).build()).await().use { res ->
            check(res.isSuccessful) { "HTTP ${res.code}" }
            try {
                file.outputStream().use { out -> res.body.byteStream().copyUpTo(largest, out) }
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        }
        return file
    }

    private fun InputStream.copyUpTo(most: Long, out: OutputStream) {
        val buffer = ByteArray(64 * 1024)
        var size = 0L
        while (true) {
            val n = read(buffer)
            if (n < 0) return
            size += n
            check(size <= most) { "over $most bytes" }
            out.write(buffer, 0, n)
        }
    }

    private companion object {
        const val TAG = "Updates"
        /** GitHub allows 60 anonymous questions an hour per address. */
        const val CHECK_EVERY_MS = 6 * 3_600_000L
    }
}
