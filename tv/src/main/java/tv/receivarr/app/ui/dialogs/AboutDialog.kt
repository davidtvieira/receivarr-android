package tv.receivarr.app.ui.dialogs

import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.core.R as CoreR
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import tv.receivarr.app.ui.components.DisclaimerCard
import tv.receivarr.app.core.data.DispatcharrVersion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import tv.receivarr.app.BuildConfig
import tv.receivarr.app.R
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.components.LogoMark
import tv.receivarr.app.ui.components.Pill
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** About: the app and the Dispatcharr it talks to. */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val container = appContainer
    val config by container.session.config.collectAsState()
    val c = Theme.colors
    val running by produceState<String?>(null) { value = container.session.source.version() }

    AppDialog(onDismiss, width = 900) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.px)) {
            LogoMark(72)
            Column {
                Text(stringResource(R.string.app_name), style = Theme.type.h2, color = c.text)
                val built = DateTimeFormatter.ofPattern("yyyy-MM-dd").format(Instant.ofEpochMilli(BuildConfig.BUILD_TIME).atZone(ZoneId.systemDefault()))
                // Version, build number (commit count), the commit and when it was made,
                // to check which build is installed.
                Text(
                    "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.GIT_COMMIT} · " +
                        stringResource(CoreR.string.about_built, "$built ${hhmm(BuildConfig.BUILD_TIME)}") +
                        if (BuildConfig.DEBUG) " · debug" else "",
                    style = Theme.type.body, color = c.muted,
                )
            }
        }
        Text(stringResource(CoreR.string.about_tagline), style = Theme.type.body, color = c.textDim)
        DisclaimerCard()

        // Simple mode has no Dispatcharr to speak of.
        if (container.session.servers?.simple != true) {
            SectionTitle("Dispatcharr")
            InfoRow(stringResource(CoreR.string.about_running)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.px), verticalAlignment = Alignment.CenterVertically) {
                    InfoValue(running?.let { "v$it" } ?: "—")
                    running?.let {
                        val ok = DispatcharrVersion.supports(it)
                        Pill(
                            stringResource(if (ok) CoreR.string.setup_supported else CoreR.string.about_not_supported),
                            if (ok) c.accentSoft else c.warning.copy(alpha = 0.18f), if (ok) c.accent else c.warning,
                        )
                    }
                }
            }
            InfoRow(stringResource(CoreR.string.about_supported)) { InfoValue("v${DispatcharrVersion.supported}") }
        }
    }
}
