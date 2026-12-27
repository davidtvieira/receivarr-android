package tv.receivarr.app.core.player

import androidx.media3.common.TrackGroup
import tv.receivarr.app.core.data.Toasts
import tv.receivarr.app.core.model.Channel

/** What the player is doing, for the overlay and the error card. */
sealed interface PlayStatus {
    data object Idle : PlayStatus
    data object Connecting : PlayStatus
    data object Playing : PlayStatus
    data class Reconnecting(val attempt: Int, val of: Int) : PlayStatus
    /** [message] is a sentence for the viewer; [reason] the technical detail. */
    data class Failed(val message: Toasts.Text, val reason: String?, val final: Boolean) : PlayStatus
}

/** One audio or subtitle track the stream offers, for the track picker. */
data class TrackOption(
    val type: Int,
    val group: TrackGroup,
    val index: Int,
    val language: String?,
    val label: String?,
    val channels: Int,
    val selected: Boolean,
)

/** The stream's choosable tracks; [subtitlesOn] is false when no text track is shown. */
data class TrackChoices(
    val audio: List<TrackOption> = emptyList(),
    val text: List<TrackOption> = emptyList(),
) {
    val subtitlesOn get() = text.any { it.selected }
    /** Worth a button only when there is something to pick. */
    val any get() = audio.size > 1 || text.isNotEmpty()
}

data class PlaybackState(
    val channel: Channel? = null,
    /** Start of the catch-up programme being replayed; null when live. */
    val replayFrom: Long? = null,
    /** [replayFrom] is the viewer going back on the live channel, not a programme picked from the guide. */
    val rewound: Boolean = false,
    val status: PlayStatus = PlayStatus.Idle,
    val paused: Boolean = false,
    /** The list the channel was picked from: CH+/CH− follow its order. */
    val order: List<Channel> = emptyList(),
    /** Home's muted live preview, not watching yet (no recents, not shown as watching). */
    val preview: Boolean = false,
)
