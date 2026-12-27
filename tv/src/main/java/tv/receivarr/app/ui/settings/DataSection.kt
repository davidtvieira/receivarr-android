package tv.receivarr.app.ui.settings

import tv.receivarr.core.R as CoreR
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.GuideRefreshButton
import tv.receivarr.app.ui.components.Dropdown
import tv.receivarr.app.core.screen.LocalSettingsDraft

/** How often channels and the guide are fetched (Simple mode only: Dispatcharr has its own schedule), and fetching them now. */
@Composable
internal fun DataSection() {
    val container = appContainer
    val draft = LocalSettingsDraft.current
    val config by container.session.config.collectAsState()
    val savedHours by container.settings.refreshHours.collectAsState(0)
    val hours = draft.shown("refresh", savedHours)
    val tv by container.tv.data.collectAsState()
    SettingsSection(stringResource(CoreR.string.settings_data)) {
        if (container.session.servers?.simple == true) {
            Setting(stringResource(CoreR.string.settings_refresh_title), stringResource(CoreR.string.settings_refresh_desc)) {
                Dropdown(
                    value = hours,
                    options = listOf(0, 1, 2, 6, 12, 24),
                    label = { h ->
                        if (h == 0) stringResource(CoreR.string.settings_refresh_auto, config.epgTtlHours)
                        else stringResource(CoreR.string.settings_refresh_hours, h)
                    },
                    onSelect = { h -> draft.pick("refresh", savedHours, h) { container.settings.saveRefreshHours(it) } },
                )
            }
            SettingDivider()
        }
        Setting(
            stringResource(CoreR.string.settings_guide_title),
            if (tv.guideLoadedAt == 0L) stringResource(CoreR.string.settings_updated_never)
            else stringResource(CoreR.string.settings_updated_at, SimpleDateFormat("dd/MM HH:mm", Locale.ROOT).format(Date(tv.guideLoadedAt))),
        ) {
            GuideRefreshButton(container)
        }
    }
}
