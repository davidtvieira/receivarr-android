package tv.receivarr.app.core.player

import tv.receivarr.app.core.model.Airing

/**
 * Whether this programme is what is being watched, on the main picture or (live) on one of
 * Multiview's screens: its details then offer no Watch.
 */
fun isOnScreen(airing: Airing, playback: PlaybackState, multiview: MultiviewState, now: Long): Boolean {
    val (channel, p) = airing
    if (multiview.extras.any { it?.id == channel.id }) return p.isLive(now)
    if (playback.channel?.id != channel.id || playback.preview) return false
    val from = playback.replayFrom ?: return p.isLive(now)
    return from in p.start until p.end || (playback.rewound && p.isLive(now))
}
