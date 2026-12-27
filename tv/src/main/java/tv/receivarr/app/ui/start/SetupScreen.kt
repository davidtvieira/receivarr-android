package tv.receivarr.app.ui.start

import tv.receivarr.app.core.ui.SecondaryButton
import tv.receivarr.app.core.tailnet.Tailnet
import tv.receivarr.app.core.screen.canGoOn
import tv.receivarr.app.core.screen.SetupStep
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import tv.receivarr.app.ui.settings.Setting
import tv.receivarr.app.ui.components.TvSwitch
import tv.receivarr.app.ui.settings.TailscaleSetting
import tv.receivarr.app.core.ui.Chip
import tv.receivarr.core.R as CoreR
import tv.receivarr.app.core.screen.Check
import tv.receivarr.app.core.screen.SetupState
import tv.receivarr.app.core.screen.SetupViewModel
import tv.receivarr.app.core.screen.COMPANION_PORT
import tv.receivarr.app.core.screen.DISPATCHARR_PORT
import tv.receivarr.app.ui.components.DisclaimerCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import tv.receivarr.app.core.screen.exposed
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Text
import kotlinx.coroutines.flow.first
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.ui.appViewModel
import tv.receivarr.app.ui.components.LogoMark
import tv.receivarr.app.core.ui.PillButton
import tv.receivarr.app.ui.components.TvTextField
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

@Composable
fun SetupScreen() {
    val vm = appViewModel(key = "setup-${appContainer.session.setupCount}") { SetupViewModel(it.settings, it.session, it.toasts) }
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Theme.colors
    val field = remember { FocusRequester() }
    val button = remember { FocusRequester() }
    val first = s.step == SetupStep.AWAY
    // Each step starts on what is most likely wanted: skipping the first, typing in the other.
    LaunchedEffect(s.step) { runCatching { (if (s.step == SetupStep.AWAY) button else field).requestFocus() } }
    BackHandler(!first || vm.canClose) { if (!vm.back()) vm.close() }

    StartCard(width = 760) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.px)) {
            LogoMark(56)
            Text(stringResource(CoreR.string.setup_title), style = Theme.type.h2, color = c.text)
        }
        Steps(s)
        when (s.step) {
            SetupStep.AWAY -> TailscaleSetting()
            SetupStep.SERVER -> {
                // There is no server behind the app to say what it is: the viewer does.
                Setting(stringResource(CoreR.string.setup_dispatcharr_switch), stringResource(CoreR.string.setup_dispatcharr_desc)) {
                    TvSwitch(!s.simple, { vm.setSimple(!it) })
                }
                if (s.simple) ListFields(vm, s, field) else AddressFields(vm, s, field)
            }
        }
        Spacer(Modifier.height(8.px))
        StepButtons(vm, s, button)
        if (first) DisclaimerCard()
    }
}

/** How far along: a bar per step, and the name of this one. */
@Composable
private fun Steps(s: SetupState) {
    val c = Theme.colors
    val at = s.step.ordinal
    val count = SetupStep.entries.size
    Column(verticalArrangement = Arrangement.spacedBy(8.px)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.px)) {
            repeat(count) { i ->
                Box(Modifier.weight(1f).height(6.px).clip(CircleShape).background(if (i <= at) c.accent else c.border))
            }
        }
        Text(stringResource(CoreR.string.setup_step, at + 1, count), style = Theme.type.label, color = c.muted)
        Text(
            stringResource(
                when (s.step) {
                    SetupStep.AWAY -> CoreR.string.setup_step_away
                    SetupStep.SERVER -> CoreR.string.setup_step_server
                },
            ),
            style = Theme.type.h3, color = c.text,
        )
    }
}

/** Simple mode: which kind of list, and where it is. */
@Composable
private fun ColumnScope.ListFields(vm: SetupViewModel, s: SetupState, field: FocusRequester) {
    val guide = remember { mutableStateOf(false) }
    val username = remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
        Chip(stringResource(CoreR.string.mode_xtream), !s.link, { vm.setLink(false) })
        Chip(stringResource(CoreR.string.mode_m3u), s.link, { vm.setLink(true) })
    }
    if (s.link) {
        TvTextField(
            s.playlist, vm::setPlaylist, stringResource(CoreR.string.setup_list_link),
            placeholder = "http://server:port/get.php?username=…&password=…&type=m3u_plus",
            keyboardType = KeyboardType.Uri, outer = field, onImeAction = { guide.value = true },
        )
        TvTextField(
            s.guide, vm::setGuide, stringResource(CoreR.string.setup_list_guide), keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Go, onImeAction = vm::next, open = guide,
        )
    } else {
        TvTextField(
            s.server, vm::setServer, stringResource(CoreR.string.setup_list_server),
            placeholder = "http://server:port", keyboardType = KeyboardType.Uri, outer = field,
            onImeAction = { username.value = true },
        )
        LoginFields(vm, s, username)
    }
}

/** Dispatcharr: its address, the login, and the companion's address (optional). */
@Composable
private fun ColumnScope.AddressFields(vm: SetupViewModel, s: SetupState, field: FocusRequester) {
    val c = Theme.colors
    fun edge(k: Check) = when (k) {
        is Check.Found -> if (k.supported && !k.exposed) c.accent else c.warning
        Check.Invalid, Check.NotFound -> c.danger
        else -> null
    }
    val username = remember { mutableStateOf(false) }
    val companion = remember { mutableStateOf(false) }
    TvTextField(
        s.address, vm::setAddress, stringResource(CoreR.string.setup_address),
        placeholder = "192.168.1.2:$DISPATCHARR_PORT", keyboardType = KeyboardType.Uri,
        outer = field, onImeAction = { username.value = true }, outline = edge(s.check),
    )
    Text(stringResource(CoreR.string.signin_hint), style = Theme.type.body, color = c.muted)
    LoginFields(vm, s, username, then = companion)
    TvTextField(
        s.companion, vm::setCompanion, stringResource(CoreR.string.setup_companion_address),
        placeholder = "192.168.1.2:$COMPANION_PORT", keyboardType = KeyboardType.Uri,
        imeAction = ImeAction.Go, onImeAction = vm::next, open = companion, outline = edge(s.companionCheck),
    )
    if (s.exposed) {
        Text(stringResource(CoreR.string.setup_http_warning), style = Theme.type.body, color = c.warning)
    }
}

/** [username] opens its keyboard from the field above; [then] the one of the field below, without which Enter connects. */
@Composable
private fun ColumnScope.LoginFields(vm: SetupViewModel, s: SetupState, username: MutableState<Boolean>, then: MutableState<Boolean>? = null) {
    // "Next" on the keyboard goes on typing in the following field.
    val password = remember { mutableStateOf(false) }
    TvTextField(
        s.username, vm::setUsername, stringResource(CoreR.string.signin_username),
        open = username, onImeAction = { password.value = true },
    )
    TvTextField(
        s.password, vm::setPassword, stringResource(CoreR.string.signin_password), password = true, open = password,
        imeAction = if (then == null) ImeAction.Go else ImeAction.Next, onImeAction = { if (then == null) vm.next() else then.value = true },
    )
}

/** Back (after the first step) and the way on; a failure shows in a toast and the field's red edge. */
@Composable
private fun StepButtons(vm: SetupViewModel, s: SetupState, button: FocusRequester) {
    val busy = s.saving || s.check == Check.Checking
    val away by Tailnet.state.collectAsStateWithLifecycle()
    val label = when {
        s.step == SetupStep.AWAY -> if (away.on) CoreR.string.setup_next else CoreR.string.setup_skip
        !s.simple && s.exposed -> CoreR.string.setup_connect_anyway
        else -> CoreR.string.setup_connect
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.px, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        if (s.step != SetupStep.AWAY) SecondaryButton(stringResource(CoreR.string.back), { vm.back() }, icon = Icons.AutoMirrored.Outlined.ArrowBack)
        PillButton(
            stringResource(label), vm::next,
            modifier = Modifier.focusRequester(button),
            enabled = s.canGoOn, loading = busy,
            icon = Icons.AutoMirrored.Outlined.ArrowForward,
        )
    }
}
