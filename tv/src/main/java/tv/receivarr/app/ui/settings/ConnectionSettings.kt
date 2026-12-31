package tv.receivarr.app.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.launch
import tv.receivarr.app.core.data.sayConnection
import tv.receivarr.app.core.tailnet.Tailnet
import tv.receivarr.app.core.tailnet.TailnetState
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.ui.components.TvSwitch
import tv.receivarr.app.ui.dialogs.CenterModal
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px
import tv.receivarr.core.R as CoreR

/** Settings only says how things stand: the switch and signing in are at server setup. */
@Composable
internal fun TailscaleInfo() {
    val s by Tailnet.state.collectAsStateWithLifecycle()
    val title = stringResource(CoreR.string.tailscale_switch)
    if (s.connected) Setting(title, "", details = { TailscaleNames(s) }) {}
    else Setting(title, if (s.on || !s.available) tailscaleStatus(s) else stringResource(CoreR.string.off)) {}
}

private val TailnetState.connected get() = on && state == "Running" && (node.isNotEmpty() || tailnet.isNotEmpty())

/** This device's name and the account, each on a line of its own, cut to fit: a mail loses its middle, so both ends can be told. */
@Composable
private fun TailscaleNames(s: TailnetState, modifier: Modifier = Modifier) = Column(modifier) {
    if (s.node.isNotEmpty()) Text(s.node, style = Theme.type.body, color = Theme.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (s.tailnet.isNotEmpty()) Text(s.tailnet, style = Theme.type.body, color = Theme.colors.muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
}

@Composable
private fun tailscaleStatus(s: TailnetState): String = when (s.state) {
    "Running" -> stringResource(CoreR.string.tailscale_connected, s.tailnet)
    "Starting", "NoState" -> stringResource(CoreR.string.tailscale_connecting)
    "NeedsLogin" -> stringResource(CoreR.string.tailscale_needs_login)
    "NeedsMachineAuth" -> stringResource(CoreR.string.tailscale_needs_approval)
    Tailnet.UNAVAILABLE -> stringResource(CoreR.string.tailscale_unavailable)
    else -> s.state
}

/** The optional way home, offered at server setup. Applies at once: it is how the server is reached. */
@Composable
internal fun TailscaleSetting() {
    val s by Tailnet.state.collectAsStateWithLifecycle()
    var code by remember { mutableStateOf(false) }
    Column {
        Setting(stringResource(CoreR.string.tailscale_switch), stringResource(if (s.available) CoreR.string.tailscale_desc else CoreR.string.tailscale_unavailable)) {
            TvSwitch(s.on, { Tailnet.set(it) }, enabled = s.available)
        }
        if (!s.on) return@Column
        val status = tailscaleStatus(s)
        // Set under the switch with no line between: the status and its button belong to it.
        Row(
            Modifier.padding(bottom = 16.px).fillMaxWidth().clip(Radii.control).background(Theme.colors.bg).padding(20.px),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.px),
        ) {
            if (s.connected) TailscaleNames(s, Modifier.weight(1f)) else Text(status, Modifier.weight(1f), style = Theme.type.body, color = Theme.colors.text)
            val signIn = s.state == "NeedsLogin" && s.loginUrl.isNotEmpty()
            // One button for both, so the focus stays on it when the one becomes the other.
            if (signIn || s.state == "Running") {
                ActionButton(
                    stringResource(if (signIn) CoreR.string.tailscale_sign_in else CoreR.string.tailscale_sign_out),
                    { if (signIn) code = true else Tailnet.signOut() },
                    icon = if (signIn) Icons.AutoMirrored.Outlined.Login else Icons.AutoMirrored.Outlined.Logout,
                )
            }
        }
    }
    // Gone by itself once signed in.
    if (code && s.state == "NeedsLogin" && s.loginUrl.isNotEmpty()) LoginCode(s.loginUrl) { code = false }
}

/** A TV has no browser to count on: Tailscale's sign-in page is opened on another device. */
@Composable
private fun LoginCode(url: String, onClose: () -> Unit) {
    val code = remember(url) { QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 0, 0) }
    CenterModal(onClose, width = 900) {
        Text(stringResource(CoreR.string.tailscale_scan), style = Theme.type.body, color = Theme.colors.text)
        // Dark on light whatever the theme, or cameras don't read it.
        Canvas(Modifier.align(Alignment.CenterHorizontally).size(420.px).background(Color(0xFFF7F7F8))) {
            val cell = size.width / code.width
            for (x in 0 until code.width) for (y in 0 until code.height) {
                if (code.get(x, y)) drawRect(Color(0xFF101114), Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
        Text(url, Modifier.align(Alignment.CenterHorizontally), style = Theme.type.body, color = Theme.colors.muted)
        CancelButton(stringResource(CoreR.string.cancel), onClose, icon = Icons.Filled.Close)
    }
}

/** A button that asks the servers whether they answer, by the way the app reaches them now. */
@Composable
internal fun ConnectionSetting(modifier: Modifier = Modifier) {
    val container = appContainer
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    Setting(stringResource(CoreR.string.connection_title), result) {
        ActionButton(stringResource(CoreR.string.connection_test), {
            val servers = container.session.servers
            if (servers != null) {
                testing = true
                result = ""
                scope.launch {
                    result = sayConnection(context, container, servers)
                    testing = false
                }
            }
        }, icon = Icons.Outlined.NetworkCheck, loading = testing, modifier = modifier)
    }
}
