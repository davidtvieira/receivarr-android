package tv.receivarr.app.core.data

import tv.receivarr.app.core.model.Recording
import tv.receivarr.app.core.model.SeriesRule
import tv.receivarr.app.core.net.RecordingsClient
import tv.receivarr.core.R

/** What a confirm dialog is about to do, and what it says first. */
sealed class Pending(
    val title: Int,
    val message: Int,
    val confirm: Int,
    val name: String,
    val channelId: String,
    private val done: Int,
    private val action: suspend (RecordingsClient) -> Unit,
) {
    class Stop(r: Recording) : Pending(
        R.string.rec_stop_title, R.string.rec_stop_message, R.string.rec_stop,
        r.title, r.channelId, R.string.rec_stopped, { it.stop(r.id) },
    )

    class Cancel(r: Recording) : Pending(
        R.string.rec_cancel_title, R.string.rec_cancel_message, R.string.rec_cancel,
        r.title, r.channelId, R.string.rec_cancelled, { it.delete(r.id) },
    )

    class Delete(r: Recording) : Pending(
        R.string.rec_delete_title, R.string.rec_delete_message, R.string.rec_delete,
        r.title, r.channelId, R.string.rec_deleted, { it.delete(r.id) },
    )

    class StopSeries(s: SeriesRule) : Pending(
        R.string.rec_series_stop_title, R.string.rec_series_stop_message, R.string.rec_stop,
        s.title, s.channelId, R.string.rec_series_stopped, { it.stopSeries(s) },
    )

    fun run(repo: RecordingsRepository) = repo.act(done, action)
}
