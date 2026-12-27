package tv.receivarr.app.ui.account

import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.ui.rememberPasswordRetry
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.Chip
import tv.receivarr.app.ui.components.ConfirmDialog
import tv.receivarr.app.ui.components.TopBar
import tv.receivarr.app.ui.theme.Safe
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * The account: who the viewer is, what they may do and when the subscription runs out;
 * and Sign out, with a confirm.
 */
@Composable
fun AccountScreen(entry: FocusRequester) {
    val container = appContainer
    val c = Theme.colors
    // Companion mode: its session; Dispatcharr mode: the same details read from Dispatcharr.
    val companionSession by container.session.session.collectAsState()
    val directSession by container.session.directSession.collectAsState()
    val session = companionSession ?: directSession
    val passwordsDiffer by container.session.passwordsDiffer.collectAsState()
    val username = container.session.credentials?.username.orEmpty()
    val account = session?.account
    var confirmSignOut by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    // Read once when the page opens and again on Refresh, all of it asked again (nothing
    // cached): streams, level, recording access, name, email, subscriptions, public IP; never polled.
    LaunchedEffect(refreshKey) {
        refreshing = true
        if (refreshKey > 0) {
            container.session.refreshEverything()
            container.recordings.refresh()
        } else {
            container.session.refreshAccount()
        }
        refreshing = false
    }

    var tab by remember { mutableStateOf(AccountTab.SUBSCRIPTION) }
    val tabs = AccountTab.entries
    // A tab with nothing to show is off (no subscriptions known, e.g. a Streamer; no access details yet).
    fun hasContent(t: AccountTab) = when (t) {
        AccountTab.SUBSCRIPTION -> !account?.providers.isNullOrEmpty()
        AccountTab.ACCESS -> account != null || session != null
    }
    val usable = tabs.filter { hasContent(it) }
    LaunchedEffect(usable) { if (tab !in usable) usable.firstOrNull()?.let { tab = it } }
    Column(Modifier.fillMaxSize()) {
    TopBar(stringResource(CoreR.string.nav_account))
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Safe.horizontal, end = Safe.horizontal, bottom = 48.px).widthIn(max = 1400.px),
        verticalArrangement = Arrangement.spacedBy(28.px),
    ) {
        AccountHeader(
            username, session, refreshing,
            refreshModifier = if (usable.isNotEmpty()) Modifier else Modifier.focusRequester(entry),
            onRefresh = { refreshKey++ },
            onSignOut = { confirmSignOut = true },
        )
        // The button goes away with the note: the focus moves to the page's first item.
        val retry = rememberPasswordRetry(container) { runCatching { entry.requestFocus() } }
        if (passwordsDiffer) PasswordNote(retry)
        AccountSummary(account)

        // The details, one tab at a time.
        Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
            tabs.forEach { t ->
                val on = t in usable
                Chip(
                    stringResource(t.label), tab == t && on, { tab = t },
                    if (t == usable.firstOrNull()) Modifier.focusRequester(entry) else Modifier,
                    enabled = on,
                )
            }
        }
        if (tab in usable) AccountDetails(tab, session)
    }
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = stringResource(CoreR.string.signout_title),
            message = stringResource(CoreR.string.signout_message),
            confirm = stringResource(CoreR.string.nav_sign_out),
            dismiss = stringResource(CoreR.string.cancel),
            danger = true,
            confirmIcon = Icons.AutoMirrored.Outlined.Logout,
            onConfirm = {
                confirmSignOut = false
                container.session.signOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}
