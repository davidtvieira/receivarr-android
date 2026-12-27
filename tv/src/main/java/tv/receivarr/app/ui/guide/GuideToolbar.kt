package tv.receivarr.app.ui.guide

import tv.receivarr.app.ui.theme.Theme
import androidx.tv.material3.Text
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import tv.receivarr.app.core.ui.RoundButton
import tv.receivarr.app.ui.components.TvTextField
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.px

/** Above the grid: search, group, and moving in time. */
@Composable
internal fun GuideToolbar(
    query: String,
    onQuery: (String) -> Unit,
    /** The search's matches: which one is shown, of how many, and going to another. */
    match: Int,
    matches: Int,
    onMatch: (Int) -> Unit,
    /** The group dropdown. */
    groups: @Composable () -> Unit,
    onEarlier: () -> Unit,
    onNow: () -> Unit,
    onLater: () -> Unit,
    /** Focused when the page is entered: the first thing on it, the search field. */
    entry: FocusRequester,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = Safe.horizontal, end = Safe.horizontal, bottom = 16.px),
        horizontalArrangement = Arrangement.spacedBy(14.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // What's shown: search and group. All controls share the search field's height.
        TvTextField(
            value = query, onValueChange = onQuery, label = "",
            placeholder = stringResource(CoreR.string.search_hint), imeAction = ImeAction.Search,
            modifier = Modifier.weight(1f),
            outer = entry,
            search = true,
        )
        if (matches > 0) {
            Text(stringResource(CoreR.string.search_match_of, match + 1, matches), style = Theme.type.body, color = Theme.colors.muted, maxLines = 1)
            RoundButton(Icons.Outlined.KeyboardArrowUp, null, { onMatch(match - 1) }, size = 56.px, contentDescription = stringResource(CoreR.string.search_previous_match))
            RoundButton(Icons.Outlined.KeyboardArrowDown, null, { onMatch(match + 1) }, size = 56.px, contentDescription = stringResource(CoreR.string.search_next_match))
        }
        groups()
        Spacer(Modifier.width(18.px))
        // When: three icon buttons of their own (the name shows to screen readers).
        Row(horizontalArrangement = Arrangement.spacedBy(12.px), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, null, onEarlier, size = 56.px, contentDescription = stringResource(CoreR.string.guide_earlier))
            RoundButton(Icons.Outlined.Schedule, null, onNow, size = 56.px, contentDescription = stringResource(CoreR.string.guide_now))
            RoundButton(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, onLater, size = 56.px, contentDescription = stringResource(CoreR.string.guide_later))
        }
    }
}
