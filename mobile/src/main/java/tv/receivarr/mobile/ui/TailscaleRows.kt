package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.ActionButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.receivarr.app.core.tailnet.Tailnet
import tv.receivarr.app.core.tailnet.TailnetState
import tv.receivarr.core.R

/** Settings only says how things stand: the switch and signing in are at server setup. */
@Composable
fun TailscaleInfo() {
    val s by Tailnet.state.collectAsStateWithLifecycle()
    val title = stringResource(R.string.tailscale_switch)
    if (s.connected) SettingRow(title, details = { TailscaleNames(s) })
    else SettingRow(title, if (s.on || !s.available) tailscaleStatus(s) else stringResource(R.string.off))
}

private val TailnetState.connected get() = on && state == "Running" && (node.isNotEmpty() || tailnet.isNotEmpty())

/** This device's name and the account, each on a line of its own, cut to fit: a mail loses its middle, so both ends can be told. */
@Composable
private fun TailscaleNames(s: TailnetState, modifier: Modifier = Modifier) = Column(modifier) {
    if (s.node.isNotEmpty()) Text(s.node, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (s.tailnet.isNotEmpty()) Text(s.tailnet, style = MaterialTheme.typography.bodySmall, color = Theme.colors.muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
}

@Composable
private fun tailscaleStatus(s: TailnetState): String = when (s.state) {
    "Running" -> stringResource(R.string.tailscale_connected, s.tailnet)
    "Starting", "NoState" -> stringResource(R.string.tailscale_connecting)
    "NeedsLogin" -> stringResource(R.string.tailscale_needs_login)
    "NeedsMachineAuth" -> stringResource(R.string.tailscale_needs_approval)
    Tailnet.UNAVAILABLE -> stringResource(R.string.tailscale_unavailable)
    else -> s.state
}

/**
 * The optional way home. Applies at once, without Save: it is how the server is reached,
 * so it is offered before there is one, at server setup.
 */
@Composable
fun TailscaleRows() {
    val s by Tailnet.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val about = if (s.available) R.string.tailscale_desc else R.string.tailscale_unavailable
    SwitchRow(stringResource(R.string.tailscale_switch), stringResource(about), s.on, { Tailnet.set(it) }, enabled = s.available)
    if (!s.on) return
    val status = tailscaleStatus(s)
    // Set into the switch's own row, with no line between: the status and its button belong to it.
    Surface(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), color = Theme.colors.bg, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (s.connected) TailscaleNames(s, Modifier.weight(1f)) else Text(status, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            if (s.state == "NeedsLogin" && s.loginUrl.isNotEmpty()) {
                ActionButton(
                    stringResource(R.string.tailscale_sign_in),
                    { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.loginUrl))) } }, Icons.AutoMirrored.Outlined.Login,
                )
            } else if (s.state == "Running") {
                ActionButton(stringResource(R.string.tailscale_sign_out), { Tailnet.signOut() }, Icons.AutoMirrored.Outlined.Logout)
            }
        }
    }
}
