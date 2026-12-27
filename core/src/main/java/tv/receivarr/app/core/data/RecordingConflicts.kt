package tv.receivarr.app.core.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import tv.receivarr.core.R
import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.player.PlaybackManager

/** A recording about to start while every stream of the account is in use. */
data class RecordingConflict(val recording: Recording, val inUse: Int, val max: Int)

/**
 * Watches the recordings about to start (from [LEAD_MS] before their start until
 * [LATE_MS] after it, while they're still only scheduled). If the account is then using all
 * its streams (what's being watched, plus the recordings already running), [conflict] says so,
 * and stays until the viewer decides: free a stream ([stopWatching]), check again ([retry]),
 * cancel the recording ([cancel]) or let it try anyway ([ignore]). It also goes away by itself
 * once a stream is free or the recording has started.
 */
class RecordingConflicts(
    private val session: SessionManager,
    private val recordings: RecordingsRepository,
    private val playback: PlaybackManager,
    private val toasts: Toasts,
    private val scope: CoroutineScope,
) {
    private val _conflict = MutableStateFlow<RecordingConflict?>(null)
    val conflict: StateFlow<RecordingConflict?> = _conflict.asStateFlow()

    /** Recordings the viewer chose to let be (ignored or cancelled): never asked about again. */
    private val settled = mutableSetOf<Int>()
    private val lock = Mutex()
    private var loop: Job? = null

    fun start() {
        if (loop != null) return
        loop = scope.launch {
            while (true) {
                runCatching { check() }
                delay(if (_conflict.value != null) 10_000 else 20_000)
            }
        }
    }

    /** The first recording due to start soon, and whether a stream is free for it. */
    private suspend fun check(fresh: Boolean = false): RecordingConflict? = lock.withLock {
        if (!recordings.available) return@withLock null.also { _conflict.value = null }
        val now = System.currentTimeMillis()
        fun due(list: List<Recording>) = list
            .filter { it.status == RecordingStatus.SCHEDULED && it.id !in settled && it.start - now in -LATE_MS..LEAD_MS }
            .minByOrNull { it.start }
        // Only ask the servers when something is due: the list first (it may have started already).
        if (due(recordings.data.value.recordings) == null && !fresh) return@withLock null.also { _conflict.value = null }
        recordings.refresh()
        val list = recordings.data.value.recordings
        val next = due(list) ?: return@withLock null.also { _conflict.value = null }
        val acc = session.refreshAccount() ?: return@withLock _conflict.value // can't tell now: keep what's shown
        if (acc.maxConnections <= 0) return@withLock null.also { _conflict.value = null }
        // Live recordings hold streams too (see RecordingsRepository.uncountedStreams).
        val inUse = session.streamsInUse(acc)
        val c = if (inUse >= acc.maxConnections) RecordingConflict(next, inUse, acc.maxConnections) else null
        _conflict.value = c
        c
    }

    /** Stops what this TV is playing (frees its stream), then checks again once Dispatcharr has let it go. */
    fun stopWatching(after: () -> Unit = {}) {
        playback.stop()
        after()
        scope.launch {
            delay(STREAM_FREED_MS)
            if (check(fresh = true) == null) toasts.info(R.string.rec_conflict_freed)
        }
    }

    fun retry() {
        scope.launch {
            val c = check(fresh = true)
            if (c == null) toasts.info(R.string.rec_conflict_freed)
            else toasts.error(R.string.rec_conflict_still, c.inUse, c.max)
        }
    }

    fun cancel() {
        val r = _conflict.value?.recording ?: return
        settled += r.id
        _conflict.value = null
        recordings.act(R.string.rec_cancelled) { it.delete(r.id) }
    }

    fun ignore() {
        _conflict.value?.recording?.let { settled += it.id }
        _conflict.value = null
    }

    private companion object {
        /** How long before its start a recording is checked. */
        const val LEAD_MS = 2 * 60_000L
        /** Still scheduled this long after its start: still worth asking about. */
        const val LATE_MS = 3 * 60_000L
        /** Dispatcharr frees a stopped stream's slot about 3 s later. */
        const val STREAM_FREED_MS = 4_000L
    }
}
