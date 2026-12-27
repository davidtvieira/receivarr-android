package tv.receivarr.app.ui.start

import tv.receivarr.core.R as CoreR
import tv.receivarr.app.core.screen.SignInViewModel
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import tv.receivarr.app.R
import tv.receivarr.app.core.net.LoginError
import tv.receivarr.app.ui.appViewModel
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.ui.components.LogoMark
import tv.receivarr.app.ui.components.Pill
import tv.receivarr.app.ui.components.TvTextField
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

@Composable
fun SignInScreen() {
    val vm = appViewModel { SignInViewModel(it.session, it.toasts) }
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Theme.colors
    val first = remember { FocusRequester() }
    val password = remember { FocusRequester() }
    val button = remember { FocusRequester() }
    val typePassword = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { first.requestFocus() }

    StartCard(width = 640, below = {
        ActionButton(
            stringResource(CoreR.string.signin_servers, vm.serversLabel),
            vm::changeServers,
            icon = Icons.Outlined.Dns,
        )
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
            LogoMark(64)
            Text(stringResource(R.string.app_name), style = Theme.type.h2, color = c.text)
            Pill(stringResource(CoreR.string.tag_beta), c.warning.copy(alpha = 0.18f), c.warning)
        }
        Text(
            stringResource(CoreR.string.signin_beta),
            style = Theme.type.body, color = c.warning,
            modifier = Modifier.fillMaxWidth()
                .background(c.warning.copy(alpha = 0.08f), Radii.control)
                .border(1.px, c.warning.copy(alpha = 0.4f), Radii.control)
                .padding(14.px),
        )
        Text(stringResource(CoreR.string.signin_hint), style = Theme.type.body, color = c.textDim)
        TvTextField(
            s.username, vm::setUsername, stringResource(CoreR.string.signin_username),
            outer = first, onImeAction = { typePassword.value = true }, autoEdit = s.username.isEmpty(),
            outline = c.danger.takeIf { s.error == LoginError.WrongLogin },
        )
        TvTextField(
            s.password, vm::setPassword, stringResource(CoreR.string.signin_password), password = true,
            imeAction = ImeAction.Go, outer = password, open = typePassword,
            outline = c.danger.takeIf { s.error != null },
            // Enter signs in straight away when both are filled; else moves on to the button.
            onImeAction = { if (s.username.isNotBlank() && s.password.isNotEmpty()) vm.signIn() else button.requestFocus() },
        )
        Spacer(Modifier.height(4.px))
        // As wide as the fields.
        ActionButton(
                stringResource(CoreR.string.signin_button),
                vm::signIn,
                icon = Icons.AutoMirrored.Outlined.Login,
                modifier = Modifier.fillMaxWidth().focusRequester(button),
                enabled = s.username.isNotBlank() && s.password.isNotEmpty(), loading = s.busy,
            )
        Text(stringResource(CoreR.string.signin_privacy), style = Theme.type.body, color = c.muted, modifier = Modifier.padding(top = 4.px))
    }
}
