package tv.receivarr.app.core.screen

import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tv.receivarr.core.R
import tv.receivarr.app.core.data.SessionManager
import tv.receivarr.app.core.data.Toasts
import tv.receivarr.app.core.model.Credentials
import tv.receivarr.app.core.net.LoginError

data class SignInState(
    val username: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val error: LoginError? = null,
)

class SignInViewModel(private val session: SessionManager, private val toasts: Toasts) : ViewModel() {
    private val _state = MutableStateFlow(SignInState())
    val state = _state.asStateFlow()

    /** Where it signs in: Dispatcharr's host, for the line under the card. */
    val serversLabel: String get() = session.servers?.dispatcharr?.substringAfter("://").orEmpty()

    // Typing doesn't clear the error the moment a key is pressed in the other field.
    fun setUsername(v: String) = _state.update { it.copy(username = v.replace("\n", ""), error = null) }
    fun setPassword(v: String) = _state.update { it.copy(password = v.replace("\n", ""), error = null) }

    /** Signs in; one at a time, and any failure ends as a message, never a crash. */
    fun signIn() {
        val s = _state.value
        if (s.busy || s.username.isBlank() || s.password.isEmpty()) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            val error = try {
                session.signIn(Credentials(s.username.trim(), s.password))
                null
            } catch (e: LoginError) {
                e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LoginError.Unreachable
            }
            _state.update { it.copy(busy = false, error = error) }
            error?.let { toasts.error(it.message()) }
        }
    }

    fun changeServers() = session.openSetup(canReturn = true)
}

/** Why a sign-in failed, as a toast. */
internal fun LoginError.message(): Int = when (this) {
    LoginError.Forbidden -> R.string.err_xc_forbidden
    LoginError.WrongLogin -> R.string.err_wrong_login
    is LoginError.Inactive -> R.string.err_account_inactive
    LoginError.Unreachable -> R.string.err_unreachable
}
