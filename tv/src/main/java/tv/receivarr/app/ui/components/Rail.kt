package tv.receivarr.app.ui.components

import tv.receivarr.core.R as CoreR
import androidx.tv.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.Icons
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.tv.material3.Text
import kotlinx.coroutines.launch
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * A titled row of cards that scrolls sideways. Rows are independent: entering one from
 * above or below always starts at its first card ([firstItem], attached by the caller to item 0).
 */
@Composable
fun Rail(
    title: String,
    modifier: Modifier = Modifier,
    firstItem: FocusRequester,
    action: (@Composable () -> Unit)? = null,
    /** A favourite category: a star after its name. */
    favourite: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.px)) {
        Row(Modifier.padding(horizontal = Safe.horizontal), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = Theme.type.h3, color = Theme.colors.text)
            if (favourite) Icon(
                Icons.Filled.Star, stringResource(CoreR.string.fav_category),
                Modifier.padding(start = 12.px).size(24.px), tint = Theme.colors.accent,
            )
            Spacer(Modifier.weight(1f))
            action?.invoke()
        }
        val state = rememberLazyListState()
        val scope = rememberCoroutineScope()
        LazyRow(
            state = state,
            // Leaving a row scrolls it back to the start, so its first card is there to come back to.
            modifier = Modifier
                // Remembers its card, for coming back from the menu or a dialog.
                .focusRestorer()
                .focusProperties { canFocus = false }
                .onFocusChanged { if (!it.hasFocus && state.firstVisibleItemIndex > 0) scope.launch { state.scrollToItem(0) } },
            contentPadding = PaddingValues(horizontal = Safe.horizontal, vertical = 22.px),
            horizontalArrangement = Arrangement.spacedBy(20.px),
            content = content,
        )
    }
}

/**
 * Card focus rules inside a column of rails. Rails are independent, not a grid: Up/Down
 * land on the first card of the rail above/below ([up] for the first rail is whatever sits
 * above it). The last card holds Right, the last rail holds Down.
 */
fun railRules(last: Boolean, up: FocusRequester?, down: FocusRequester?): FocusProperties.() -> Unit = {
    if (last) right = FocusRequester.Cancel
    if (up != null) this.up = up
    this.down = down ?: FocusRequester.Cancel
}

/** For lists that keep the focused item in the middle, the list moving under it. */
@OptIn(ExperimentalFoundationApi::class)
val CentreBringIntoView = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset - (containerSize - size) / 2f
}
