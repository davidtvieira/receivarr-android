package tv.receivarr.mobile.ui

import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.SecondaryButton
import tv.receivarr.app.core.ui.RoundButton
import tv.receivarr.app.core.ui.Chip
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.Dns
import tv.receivarr.app.core.tailnet.Tailnet
import tv.receivarr.app.core.screen.canGoOn
import tv.receivarr.app.core.screen.SetupStep
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import tv.receivarr.app.core.screen.exposed
import tv.receivarr.app.core.ui.Logo
import tv.receivarr.app.core.ui.drawLogo
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import tv.receivarr.core.R as CoreR
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.app.core.screen.COMPANION_PORT
import tv.receivarr.app.core.screen.Check
import tv.receivarr.app.core.screen.DISPATCHARR_PORT
import tv.receivarr.app.core.screen.SetupState
import tv.receivarr.app.core.screen.SetupViewModel
import tv.receivarr.app.core.screen.SignInViewModel
import tv.receivarr.mobile.R

/** A centred column that scrolls above the keyboard; not stretched across a tablet. */
@Composable
private fun StartColumn(title: String, content: @Composable ColumnScope.() -> Unit) {
    val accent = Theme.colors.accent
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(24.dp).wrapContentSize(Alignment.Center).widthIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(48.dp)) { drawLogo(accent, unit = size.width / Logo.BOX) }
            Text(title, style = MaterialTheme.typography.headlineMedium)
        }
        content()
    }
}

/** A login's name, offered to password managers as one. */
@Composable
private fun UsernameField(value: String, onChange: (String) -> Unit, isError: Boolean = false) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().semantics { contentType = ContentType.Username },
        label = { Text(stringResource(CoreR.string.signin_username)) },
        singleLine = true, isError = isError,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false),
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, onGo: () -> Unit, isError: Boolean = false, last: Boolean = true) {
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().semantics { contentType = ContentType.Password },
        label = { Text(stringResource(CoreR.string.signin_password)) },
        singleLine = true, isError = isError,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            RoundButton(
                if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                stringResource(if (shown) CoreR.string.password_hide else CoreR.string.password_show), { shown = !shown },
            )
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (last) ImeAction.Go else ImeAction.Next, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
    )
}

/** Dispatcharr: its address, the login, and the companion's address (optional). */
@Composable
private fun AddressFields(s: SetupState, vm: SetupViewModel) {
    @Composable
    fun Field(value: String, onChange: (String) -> Unit, label: Int, check: Check, hint: String, last: Boolean = false) {
        OutlinedTextField(
            value, onChange, Modifier.fillMaxWidth(),
            label = { Text(stringResource(label)) },
            placeholder = { Text(hint) },
            singleLine = true,
            isError = check == Check.Invalid || check == Check.NotFound,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = if (last) ImeAction.Go else ImeAction.Next, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onGo = { vm.next() }),
        )
    }
    Field(s.address, vm::setAddress, CoreR.string.setup_address, s.check, "192.168.1.2:$DISPATCHARR_PORT")
    Text(stringResource(CoreR.string.signin_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    LoginFields(s, vm, last = false)
    Field(s.companion, vm::setCompanion, CoreR.string.setup_companion_address, s.companionCheck, "192.168.1.2:$COMPANION_PORT", last = true)
    if (s.exposed) {
        Text(stringResource(CoreR.string.setup_http_warning), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LoginFields(s: SetupState, vm: SetupViewModel, last: Boolean) {
    UsernameField(s.username, vm::setUsername)
    PasswordField(s.password, vm::setPassword, onGo = { vm.next() }, last = last)
}

/** Simple mode: an M3U link, or a provider's Xtream Codes login. */
@Composable
private fun ListFields(s: SetupState, vm: SetupViewModel) {
    @Composable
    fun Field(value: String, onChange: (String) -> Unit, label: Int, hint: String = "", last: Boolean = false) {
        OutlinedTextField(
            value, onChange, Modifier.fillMaxWidth(),
            label = { Text(stringResource(label)) },
            placeholder = { Text(hint) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = if (last) ImeAction.Go else ImeAction.Next, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onGo = { vm.next() }),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(stringResource(CoreR.string.mode_xtream), !s.link, { vm.setLink(false) })
        Chip(stringResource(CoreR.string.mode_m3u), s.link, { vm.setLink(true) })
    }
    if (s.link) {
        Field(s.playlist, vm::setPlaylist, CoreR.string.setup_list_link, "http://server:port/get.php?username=…&password=…")
        Field(s.guide, vm::setGuide, CoreR.string.setup_list_guide, last = true)
    } else {
        Field(s.server, vm::setServer, CoreR.string.setup_list_server, "http://server:port")
        LoginFields(s, vm, last = true)
    }
}

@Composable
fun SetupScreen(container: CoreContainer) {
    val vm = viewModel(key = "setup-${container.session.setupCount}") { SetupViewModel(container.settings, container.session, container.toasts) }
    val s by vm.state.collectAsStateWithLifecycle()
    val first = s.step == SetupStep.AWAY
    BackHandler(!first || vm.canClose) { if (!vm.back()) vm.close() }
    StartColumn(stringResource(CoreR.string.setup_title)) {
        Steps(s)
        when (s.step) {
            SetupStep.AWAY -> Group { TailscaleRows() }
            SetupStep.SERVER -> {
                // There is no server behind the app to say what it is: the viewer does.
                Group {
                    SwitchRow(stringResource(CoreR.string.setup_dispatcharr_switch), stringResource(CoreR.string.setup_dispatcharr_desc), !s.simple, { vm.setSimple(!it) })
                }
                if (s.simple) ListFields(s, vm) else AddressFields(s, vm)
            }
        }
        val busy = s.saving || s.check == Check.Checking
        val away by Tailnet.state.collectAsStateWithLifecycle()
        val label = when {
            first -> if (away.on) CoreR.string.setup_next else CoreR.string.setup_skip
            !s.simple && s.exposed -> CoreR.string.setup_connect_anyway
            else -> CoreR.string.setup_connect
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!first) SecondaryButton(stringResource(CoreR.string.back), { vm.back() }, Icons.AutoMirrored.Outlined.ArrowBack)
            ActionButton(stringResource(label), { vm.next() }, Icons.AutoMirrored.Outlined.ArrowForward, Modifier.weight(1f), enabled = s.canGoOn, loading = busy)
        }
        if (first) Text(stringResource(CoreR.string.disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** How far along: a bar per step, and the name of this one. */
@Composable
private fun Steps(s: SetupState) {
    val at = s.step.ordinal
    val count = SetupStep.entries.size
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(count) { i ->
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if (i <= at) Theme.colors.accent else Theme.colors.border))
            }
        }
        Text(stringResource(CoreR.string.setup_step, at + 1, count), style = MaterialTheme.typography.labelMedium, color = Theme.colors.muted)
        Text(
            stringResource(
                when (s.step) {
                    SetupStep.AWAY -> CoreR.string.setup_step_away
                    SetupStep.SERVER -> CoreR.string.setup_step_server
                },
            ),
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

@Composable
fun SignInScreen(container: CoreContainer) {
    val vm = viewModel(key = "signin-${container.session.setupCount}") { SignInViewModel(container.session, container.toasts) }
    val s by vm.state.collectAsStateWithLifecycle()
    StartColumn(stringResource(R.string.signin_title)) {
        Pill(stringResource(CoreR.string.tag_beta), Theme.colors.warning.copy(alpha = 0.18f), Theme.colors.warning)
        Text(stringResource(CoreR.string.signin_beta), color = Theme.colors.warning, style = MaterialTheme.typography.bodySmall)
        Text(stringResource(CoreR.string.signin_hint), style = MaterialTheme.typography.bodyMedium)
        Text(vm.serversLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        UsernameField(s.username, vm::setUsername, isError = s.error != null)
        PasswordField(s.password, vm::setPassword, onGo = { vm.signIn() }, isError = s.error != null)
        ActionButton(
            stringResource(CoreR.string.signin_button), { vm.signIn() }, Icons.AutoMirrored.Outlined.Login, Modifier.fillMaxWidth(),
            enabled = s.username.isNotBlank() && s.password.isNotEmpty(), loading = s.busy,
        )
        SecondaryButton(stringResource(CoreR.string.settings_change), { vm.changeServers() }, Icons.Outlined.Dns)
        Text(stringResource(CoreR.string.signin_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
