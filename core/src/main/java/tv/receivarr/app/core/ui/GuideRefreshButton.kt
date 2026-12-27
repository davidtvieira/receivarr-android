package tv.receivarr.app.core.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.core.R

/** Settings > Refresh now: fetches the channels and the guide, and a toast says whether the guide came. */
@Composable
fun GuideRefreshButton(container: CoreContainer) {
    val refreshing by container.tv.loading.collectAsState()
    /** When the guide was last fetched, as it was on pressing; null: not asked from here. */
    var before by remember { mutableStateOf<Long?>(null) }
    val ended by container.tv.ended.collectAsState()
    LaunchedEffect(ended) {
        val was = before
        if (was != null) {
            before = null
            if (container.tv.data.value.guideLoadedAt != was) container.toasts.info(R.string.settings_guide_updated)
            else container.toasts.failed(R.string.settings_guide_not_updated, container.tv.guideError)
        }
    }
    ActionButton(
        stringResource(R.string.settings_refresh_now),
        { before = container.tv.data.value.guideLoadedAt; container.session.refreshNow() },
        Icons.Outlined.Refresh, loading = refreshing,
    )
}
