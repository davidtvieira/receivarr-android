package tv.receivarr.app.ui

import tv.receivarr.app.core.screen.HomeViewModel
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import tv.receivarr.app.AppContainer
import tv.receivarr.app.ReceivarrApp
import tv.receivarr.app.core.model.Channel

/** The process-wide container, from any composable. */
val appContainer: AppContainer
    @Composable get() = (LocalContext.current.applicationContext as ReceivarrApp).container

/** A ViewModel built from the container: `val vm = appViewModel { HomeViewModel(it.tv, it.user) }`. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = appContainer
    return viewModel(key = key) { create(container) }
}

/**
 * Every channel, read when asked (not while composing): what a channel opened from a browse
 * page zaps through.
 */
@Composable
fun allChannelsProvider(): () -> List<Channel> {
    val tv = appContainer.tv
    return { tv.data.value.channels }
}
