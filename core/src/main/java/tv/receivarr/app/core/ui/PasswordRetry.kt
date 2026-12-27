package tv.receivarr.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import tv.receivarr.app.core.CoreContainer
import tv.receivarr.core.R

/** The account note's Try again: asks Dispatcharr once with the password already saved, and says how it went. */
class PasswordRetry(private val go: (PasswordRetry) -> Unit) {
    var trying by mutableStateOf(false)
        internal set

    fun start() { if (!trying) go(this) }
}

/** [onSame]: they are the same now, and what was off is on. */
@Composable
fun rememberPasswordRetry(container: CoreContainer, onSame: () -> Unit = {}): PasswordRetry {
    val scope = rememberCoroutineScope()
    return remember {
        PasswordRetry { state ->
            scope.launch {
                state.trying = true
                // What the last try said would hide what this one has to say.
                container.toasts.current.value?.takeIf { it.text.id == R.string.passwords_still_differ || it.text.id == R.string.passwords_no_answer }?.let { container.toasts.dismiss(it.id) }
                container.session.refreshEverything()
                container.recordings.refresh()
                state.trying = false
                if (container.session.passwordsDiffer.value) container.toasts.error(if (container.session.viewer()?.unanswered == true) R.string.passwords_no_answer else R.string.passwords_still_differ)
                else {
                    container.toasts.info(R.string.passwords_same)
                    onSame()
                }
            }
        }
    }
}
