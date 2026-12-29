package tv.receivarr.app.core.player

/** Coming back to a channel: whether its picture is there again, and when waiting longer is no use. */
class PictureReturn(
    /** Pictures shown so far, when the viewer came back. */
    private val before: Int,
) {
    enum class Step { WAIT, THERE, RESTART }

    private var silentMs = 0L
    private var restarted = false

    /**
     * Asked every [passedMs]. [shown]: pictures shown so far, counted from 0 again by a decoder that
     * starts anew. [playing]: the stream is running. One that is still loading is given its time.
     */
    fun look(shown: Int, playing: Boolean, passedMs: Long): Step {
        if (shown > 0 && shown != before) return Step.THERE
        silentMs = if (playing) silentMs + passedMs else 0
        if (restarted || silentMs < RESTART_MS) return Step.WAIT
        restarted = true
        return Step.RESTART
    }

    companion object {
        /** Sound without a picture for this long: the stream is opened again, once. */
        const val RESTART_MS = 5_000L
    }
}
