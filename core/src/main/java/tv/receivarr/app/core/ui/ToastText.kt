package tv.receivarr.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import tv.receivarr.app.core.data.Toasts

/** A toast's words, in the app's language; texts inside it too. */
@Composable
fun Toasts.Text.resolve(): String = stringResource(id, *args.map { if (it is Toasts.Text) it.resolve() else it }.toTypedArray())
