package tv.receivarr.app.ui.account

import tv.receivarr.app.core.ui.expiryColour
import tv.receivarr.app.core.ui.expiryText
import tv.receivarr.app.core.ui.providerName
import tv.receivarr.app.core.ui.levelLabel
import tv.receivarr.app.core.ui.daysLeft
import tv.receivarr.app.core.ui.longDate
import tv.receivarr.app.core.ui.flag
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import tv.receivarr.app.core.model.Account
import tv.receivarr.app.core.model.Session
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.ui.components.Pill
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * Who: a round avatar with the initial, the name with its role beside it, name and email under
 * (when known); Refresh and Sign out at the right.
 */
@Composable
internal fun AccountHeader(
    username: String,
    session: Session?,
    refreshing: Boolean,
    refreshModifier: Modifier,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
) {
    val c = Theme.colors
    val account = session?.account
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.px)) {
        Box(Modifier.size(88.px).clip(CircleShape).background(c.accentSoft), contentAlignment = Alignment.Center) {
            Text(username.take(1).uppercase(), style = Theme.type.h1, color = c.accent)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.px)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.px), verticalAlignment = Alignment.CenterVertically) {
                Text(username, style = Theme.type.h1, color = c.text, maxLines = 1)
                session?.let { Pill(stringResource(levelLabel(it.level)), c.tint, c.textDim) }
            }
            listOfNotNull(account?.name, account?.email).takeIf { it.isNotEmpty() }?.let {
                Text(it.joinToString(" · "), style = Theme.type.body, color = c.muted, maxLines = 1)
            }
        }
        ActionButton(
            stringResource(CoreR.string.account_refresh),
            { if (!refreshing) onRefresh() }, icon = Icons.Outlined.Refresh,
            modifier = refreshModifier,
        )
        DangerButton(stringResource(CoreR.string.nav_sign_out), onSignOut, icon = Icons.AutoMirrored.Outlined.Logout)
    }
}

/**
 * At a glance: the next expiry, streams in use, where Dispatcharr goes out from. All as tall
 * as the tallest, content centred.
 */
@Composable
internal fun AccountSummary(account: Account?) {
    val container = appContainer
    val xtream by container.session.account.collectAsState()
    val publicIp by container.session.publicIp.collectAsState()
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(20.px)) {
        val next = account?.providers?.minByOrNull { it.expires }
        StatCard(stringResource(CoreR.string.account_tab_subs), Modifier.weight(1f)) {
            if (next == null) StatValue("—")
            else {
                val d = daysLeft(next.expires)
                StatValue(expiryText(d), expiryColour(d))
                StatNote(providerName(next.name) + " · " + longDate(next.expires))
            }
        }
        StatCard(stringResource(CoreR.string.account_streams), Modifier.weight(1f)) {
            // Live recordings hold streams too.
            StatValue(xtream?.let { "${container.session.streamsInUse(it)} / ${it.maxConnections}" } ?: "—")
        }
        StatCard(stringResource(CoreR.string.account_public_ip), Modifier.weight(1f)) {
            StatValue(publicIp?.let { listOfNotNull(flag(it.country), it.ip).joinToString("  ") } ?: "—")
            publicIp?.city?.takeIf { it.isNotBlank() }?.let { StatNote(it) }
        }
    }
}
