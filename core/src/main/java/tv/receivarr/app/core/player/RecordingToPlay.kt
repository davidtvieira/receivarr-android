package tv.receivarr.app.core.player

import tv.receivarr.app.core.model.Channel

/** A finished recording to play: its file, and what to show about it. */
data class RecordingToPlay(
    val url: String,
    val title: String,
    val channel: Channel?,
    /** What was really recorded (epoch ms), for the "when" line. */
    val from: Long,
    val to: Long,
)
