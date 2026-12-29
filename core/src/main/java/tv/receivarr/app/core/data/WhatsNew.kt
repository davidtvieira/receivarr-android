package tv.receivarr.app.core.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * "What's new": the lines written for [VERSION] (R.array.whats_new_tv and whats_new_mobile), shown once after
 * an update and in About whenever asked. A new install has nothing to compare with, so it isn't shown there.
 */
class WhatsNew(private val context: Context, private val settings: DeviceSettings, private val scope: CoroutineScope) {
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()

    fun start() = scope.launch {
        val seen = settings.seenNews.first()
        if (seen == VERSION) return@launch
        if (seen == null && justInstalled()) settings.saveSeenNews(VERSION) else _open.value = true
    }

    fun show() { _open.value = true }

    fun close() {
        _open.value = false
        scope.launch { settings.saveSeenNews(VERSION) }
    }

    /** Never updated since it was installed. */
    private fun justInstalled(): Boolean = context.packageManager.getPackageInfo(context.packageName, 0).let { it.firstInstallTime == it.lastUpdateTime }

    companion object {
        /** The version the lines are about. Changed together with them. */
        const val VERSION = "0.1.2"
    }
}
