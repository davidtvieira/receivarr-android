package tv.receivarr.app.ui.account

import tv.receivarr.app.core.ui.expiryColour
import tv.receivarr.app.core.ui.expiryText
import tv.receivarr.app.core.model.RecordingStatus
import tv.receivarr.app.core.ui.daysLeft
import tv.receivarr.app.core.ui.longDate
import tv.receivarr.app.core.ui.providerName
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.model.Session
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

internal enum class AccountTab(val label: Int) {
    SUBSCRIPTION(CoreR.string.account_tab_subs),
    ACCESS(CoreR.string.account_access),
}

/** The open tab's lines, on a card. */
@Composable
internal fun AccountDetails(tab: AccountTab, session: Session?) {
    val container = appContainer
    val c = Theme.colors
    val config by container.session.config.collectAsState()
    val recordings by container.recordings.data.collectAsState()
    val account = session?.account
    Column(
        Modifier.fillMaxWidth().clip(Radii.card).background(c.surface).padding(horizontal = 28.px, vertical = 12.px),
    ) {
        when (tab) {
            AccountTab.SUBSCRIPTION -> account?.providers.orEmpty().forEach { p ->
                val d = daysLeft(p.expires)
                DetailRow(providerName(p.name), longDate(p.expires) + " · " + expiryText(d), expiryColour(d), boldLabel = true)
            }
            AccountTab.ACCESS -> {
                account?.let { a ->
                    DetailRow(stringResource(CoreR.string.account_catchup), stringResource(if (a.catchup) CoreR.string.yes else CoreR.string.no))
                    DetailRow(
                        stringResource(CoreR.string.account_on_demand),
                        listOfNotNull(stringResource(CoreR.string.account_movies).takeIf { a.movies }, stringResource(CoreR.string.account_series).takeIf { a.series })
                            .joinToString(", ").ifEmpty { stringResource(CoreR.string.no) },
                    )
                }
                session?.let { s ->
                    DetailRow(
                        stringResource(CoreR.string.account_recordings),
                        stringResource(when (s.dvr) { DvrAccess.MANAGE -> CoreR.string.dvr_manage; DvrAccess.VIEW -> CoreR.string.dvr_view; DvrAccess.NONE -> CoreR.string.dvr_none }),
                    )
                    if (s.dvr != DvrAccess.NONE) {
                        val running = recordings.recordings.count { it.status == RecordingStatus.RECORDING }
                        val most = if (config.maxRecordings < 0) account?.streamLimit ?: 0 else config.maxRecordings
                        DetailRow(
                            stringResource(CoreR.string.account_rec_at_once),
                            when {
                                most > 0 -> "$running / $most"
                                running > 0 -> stringResource(CoreR.string.account_rec_now_no_limit, running)
                                else -> stringResource(CoreR.string.account_rec_no_limit)
                            },
                        )
                    }
                    if (account?.hideAdult == true) DetailRow(stringResource(CoreR.string.account_adult), stringResource(CoreR.string.account_hidden))
                }
            }
        }
    }
}
