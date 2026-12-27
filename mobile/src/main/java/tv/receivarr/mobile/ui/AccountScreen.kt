package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.expiryColour
import tv.receivarr.app.core.ui.expiryText
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import tv.receivarr.app.core.ui.rememberPasswordRetry
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.WarningButton
import tv.receivarr.app.core.ui.DangerButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalClipboardManager
import tv.receivarr.app.core.model.RecordingStatus
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.model.DvrAccess
import tv.receivarr.app.core.ui.daysLeft
import tv.receivarr.app.core.ui.flag
import tv.receivarr.app.core.ui.levelLabel
import tv.receivarr.app.core.ui.longDate
import tv.receivarr.app.core.ui.providerName
import tv.receivarr.core.R as CoreR

/** Who's signed in, at a glance, and the details the TV shows in tabs, one group each. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(container: CoreContainer, onBack: () -> Unit) {
    val companionSession by container.session.session.collectAsStateWithLifecycle()
    val directSession by container.session.directSession.collectAsStateWithLifecycle()
    val session = companionSession ?: directSession
    val config by container.session.config.collectAsStateWithLifecycle()
    val xtream by container.session.account.collectAsStateWithLifecycle()
    val publicIp by container.session.publicIp.collectAsStateWithLifecycle()
    val passwordsDiffer by container.session.passwordsDiffer.collectAsStateWithLifecycle()
    val account = session?.account
    val username = container.session.credentials?.username.orEmpty()
    val recordings by container.recordings.data.collectAsStateWithLifecycle()
    var refreshing by remember { mutableStateOf(false) }
    var key by remember { mutableIntStateOf(0) }
    var signingOut by remember { mutableStateOf(false) }
    // Read when the page opens and again on Refresh, never polled.
    LaunchedEffect(key) {
        refreshing = true
        if (key > 0) {
            container.session.refreshEverything()
            container.recordings.refresh()
        } else {
            container.session.refreshAccount()
        }
        refreshing = false
    }

    Page(stringResource(CoreR.string.nav_account), navigation = { BackButton(onBack) }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(64.dp).background(Theme.colors.accentSoft, CircleShape), contentAlignment = Alignment.Center) {
                    Text(username.take(1).uppercase(), style = MaterialTheme.typography.headlineSmall, color = Theme.colors.accent)
                }
                Column(Modifier.weight(1f)) {
                    Text(username, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    listOfNotNull(account?.name, account?.email).takeIf { it.isNotEmpty() }?.let { Detail(it.joinToString(" · ")) }
                    session?.let { Pill(stringResource(levelLabel(it.level))) }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(stringResource(CoreR.string.account_refresh), { key++ }, Icons.Outlined.Refresh, Modifier.weight(1f), enabled = !refreshing)
                DangerButton(stringResource(CoreR.string.nav_sign_out), { signingOut = true }, Icons.AutoMirrored.Outlined.Logout, Modifier.weight(1f))
            }

            val retry = rememberPasswordRetry(container)
            if (passwordsDiffer) Row(
                Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp).fillMaxWidth().background(Theme.colors.warning.copy(alpha = 0.18f), RoundedCornerShape(16.dp)).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.Info, null, tint = Theme.colors.warning)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(CoreR.string.passwords_differ_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(CoreR.string.passwords_differ), style = MaterialTheme.typography.bodyMedium)
                    WarningButton(stringResource(CoreR.string.passwords_try_again), retry::start, Icons.Outlined.Refresh, loading = retry.trying)
                }
            }

            SectionTitle(stringResource(CoreR.string.account_tab_subs))
            Group {
                val providers = account?.providers.orEmpty()
                if (providers.isEmpty()) SettingRow("—")
                providers.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider()
                    val d = daysLeft(p.expires)
                    SettingRow(providerName(p.name), longDate(p.expires)) {
                        Value(expiryText(d), expiryColour(d))
                    }
                }
                HorizontalDivider()
                // Live recordings hold streams too.
                SettingRow(stringResource(CoreR.string.account_streams)) {
                    Value(xtream?.let { "${container.session.streamsInUse(it)} / ${it.maxConnections}" } ?: "—")
                }
                HorizontalDivider()
                val clipboard = LocalClipboardManager.current
                val copy: (() -> Unit)? = publicIp?.let { ip -> { clipboard.setText(AnnotatedString(ip.ip)); container.toasts.info(CoreR.string.ip_copied) } }
                SettingRow(stringResource(CoreR.string.account_public_ip), publicIp?.city.orEmpty(), onClick = copy) {
                    Value(publicIp?.let { listOfNotNull(flag(it.country), it.ip).joinToString("  ") } ?: "—")
                }
            }

            if (account != null || session != null) {
                SectionTitle(stringResource(CoreR.string.account_access))
                Group {
                    account?.let { a ->
                        SettingRow(stringResource(CoreR.string.account_catchup)) { Value(stringResource(if (a.catchup) CoreR.string.yes else CoreR.string.no)) }
                        HorizontalDivider()
                        val none = stringResource(CoreR.string.no)
                        val onDemand = listOfNotNull(
                            stringResource(CoreR.string.account_movies).takeIf { a.movies },
                            stringResource(CoreR.string.account_series).takeIf { a.series },
                        ).joinToString(", ").ifEmpty { none }
                        SettingRow(stringResource(CoreR.string.account_on_demand)) { Value(onDemand) }
                        HorizontalDivider()
                    }
                    session?.let { s ->
                        SettingRow(stringResource(CoreR.string.account_recordings)) {
                            Value(stringResource(when (s.dvr) { DvrAccess.MANAGE -> CoreR.string.dvr_manage; DvrAccess.VIEW -> CoreR.string.dvr_view; DvrAccess.NONE -> CoreR.string.dvr_none }))
                        }
                        if (s.dvr != DvrAccess.NONE) {
                            val running = recordings.recordings.count { it.status == RecordingStatus.RECORDING }
                            val most = if (config.maxRecordings < 0) account?.streamLimit ?: 0 else config.maxRecordings
                            HorizontalDivider()
                            SettingRow(stringResource(CoreR.string.account_rec_at_once)) {
                                Value(when {
                                    most > 0 -> "$running / $most"
                                    running > 0 -> stringResource(CoreR.string.account_rec_now_no_limit, running)
                                    else -> stringResource(CoreR.string.account_rec_no_limit)
                                })
                            }
                        }
                        if (account?.hideAdult == true) {
                            HorizontalDivider()
                            SettingRow(stringResource(CoreR.string.account_adult)) { Value(stringResource(CoreR.string.account_hidden)) }
                        }
                    }
                }
            }
        }
    }

    if (signingOut) Confirm(
        stringResource(CoreR.string.signout_title), stringResource(CoreR.string.signout_message), stringResource(CoreR.string.nav_sign_out),
        danger = true, icon = Icons.AutoMirrored.Outlined.Logout,
        onConfirm = { signingOut = false; container.session.signOut() }, onDismiss = { signingOut = false },
    )
}

@Composable
private fun Value(text: String, color: Color = MaterialTheme.colorScheme.onSurface) =
    Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color)
