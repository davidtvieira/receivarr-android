package tv.receivarr.app.ui.player

import tv.receivarr.app.core.player.trackLabel
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.player.TrackChoices
import tv.receivarr.app.core.player.TrackOption
import tv.receivarr.app.core.ui.Chip
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.dialogs.AppDialog
import tv.receivarr.app.ui.dialogs.SectionTitle
import tv.receivarr.app.ui.theme.px

/** Audio and subtitle picker; focus starts on the track playing now. Picking keeps the dialog open. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TracksDialog(
    tracks: TrackChoices,
    onSelect: (TrackOption) -> Unit,
    onSubtitlesOff: () -> Unit,
    onDismiss: () -> Unit,
) {
    val current = rememberFocusWhenShown()
    // The first selected chip gets the focus requester; falls back to the first chip.
    val focusAt = tracks.audio.indexOfFirst { it.selected }.coerceAtLeast(0)

    AppDialog(onDismiss, width = 900) {
        if (tracks.audio.isNotEmpty()) {
            SectionTitle(stringResource(CoreR.string.tracks_audio))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
                tracks.audio.forEachIndexed { i, t ->
                    Chip(
                        trackLabel(t, i), t.selected, { onSelect(t) },
                        if (i == focusAt) Modifier.focusRequester(current) else Modifier,
                    )
                }
            }
        }
        if (tracks.text.isNotEmpty()) {
            SectionTitle(stringResource(CoreR.string.tracks_subtitles), Modifier.padding(top = 12.px))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.px), verticalArrangement = Arrangement.spacedBy(12.px)) {
                val first = if (tracks.audio.isEmpty()) Modifier.focusRequester(current) else Modifier
                Chip(stringResource(CoreR.string.tracks_off), !tracks.subtitlesOn, onSubtitlesOff, first)
                tracks.text.forEachIndexed { i, t -> Chip(trackLabel(t, i), t.selected, { onSelect(t) }) }
            }
        }
    }
}
