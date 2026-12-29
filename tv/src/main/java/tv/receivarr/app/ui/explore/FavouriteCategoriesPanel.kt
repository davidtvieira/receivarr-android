package tv.receivarr.app.ui.explore

import tv.receivarr.app.core.data.categoryCounts
import tv.receivarr.app.ui.components.TvTextField
import tv.receivarr.app.core.util.fold
import androidx.compose.ui.text.input.ImeAction
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.core.ui.DangerButton
import tv.receivarr.app.core.data.missingCategories
import tv.receivarr.app.ui.components.ConfirmDialog
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.alpha
import tv.receivarr.app.core.ui.CancelButton
import tv.receivarr.app.core.ui.Chip
import tv.receivarr.app.ui.components.LocalPanelClose
import tv.receivarr.app.ui.components.SidePanel
import tv.receivarr.app.ui.components.animatePlacement
import tv.receivarr.app.ui.components.longPress
import tv.receivarr.app.ui.components.rememberFocusWhenShown
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * Picks the favourite categories (they shape Home's rows). Every category in the guide, the
 * most common first; OK toggles one, saved straight away (synced through the companion).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FavouriteCategoriesPanel(onDismiss: () -> Unit) {
    val container = appContainer
    val tv by container.tv.data.collectAsState()
    val user by container.user.data.collectAsState()
    // Picks are a draft until Save; Cancel or Back leaves the saved list as it was.
    var draft by remember { mutableStateOf(user.profile.favCats.distinctBy { it.lowercase() }) }
    val chosen = draft.map { it.lowercase() }.toSet()
    val counts = remember(tv.guide) { categoryCounts(tv.guide.values.asSequence().flatten()) }
    val all = counts.map { it.first }
    val programmes = counts.toMap()
    // Two groups: the chosen ones (in the order picked), then every other, the most common first.
    val mine = draft.map { f -> all.firstOrNull { it.equals(f, ignoreCase = true) } ?: f }.distinctBy { it.lowercase() }
    val missing = missingCategories(mine, all)
    var clearing by remember { mutableStateOf(false) }
    val rest = all.filterNot { it.lowercase() in chosen }
    val shown = mine + rest
    // The search narrows the others; the picked ones stay in sight.
    var query by remember { mutableStateOf("") }
    val found = rest.filter { query.trim().fold() in it.fold() }
    val first = rememberFocusWhenShown()
    // The picked category being moved (hold OK to pick up; Left / Right move it; OK or Back puts it down).
    var moving by remember { mutableStateOf<String?>(null) }
    fun move(cat: String, by: Int) {
        val i = draft.indexOfFirst { it.equals(cat, ignoreCase = true) }
        val j = i + by
        if (i < 0 || j !in draft.indices) return
        draft = draft.toMutableList().apply { add(j, removeAt(i)) }
    }

    fun toggle(cat: String) {
        val key = cat.lowercase()
        draft = (if (key in chosen) draft.filterNot { it.lowercase() == key } else draft + cat).distinctBy { it.lowercase() }
    }

    // As the other panels: 56 px of margin all round, a clear gap under the header.
    SidePanel(onDismiss, width = 900, scroll = false) {
      Column(Modifier.padding(start = 56.px, end = 56.px, top = 56.px), verticalArrangement = Arrangement.spacedBy(32.px)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.px)) {
            Text(stringResource(CoreR.string.home_fav_cats_link), style = Theme.type.h2, color = Theme.colors.text)
            Text(stringResource(CoreR.string.fav_cats_hint), style = Theme.type.body, color = Theme.colors.muted)
        }
        if (shown.isNotEmpty()) TvTextField(
            value = query, onValueChange = { query = it }, label = "",
            placeholder = stringResource(CoreR.string.fav_cats_search), imeAction = ImeAction.Search,
            modifier = Modifier.fillMaxWidth(), search = true,
        )
        if (shown.isEmpty()) {
            Text(stringResource(CoreR.string.fav_cats_none), style = Theme.type.body, color = Theme.colors.textDim)
        } else {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 4.px, bottom = 8.px),
                verticalArrangement = Arrangement.spacedBy(44.px),
            ) {
                @Composable
                fun Section(title: String, cats: List<String>, offset: Int, hint: String? = null, reorder: Boolean = false) {
                    Column(verticalArrangement = Arrangement.spacedBy(20.px)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.px)) {
                            Text(title, style = Theme.type.label, color = Theme.colors.muted)
                            if (hint != null) Text(hint, style = Theme.type.body, color = Theme.colors.textDim)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.px), verticalArrangement = Arrangement.spacedBy(18.px)) {
                            cats.forEachIndexed { i, cat ->
                                // Keyed, so focus travels with a chip as it moves.
                                key(cat.lowercase()) {
                                    val on = cat.lowercase() in chosen
                                    val isMoving = reorder && moving == cat
                                    val gone = cat in missing
                                    Chip(
                                        if (gone) "$cat · ${stringResource(CoreR.string.fav_cats_missing)}" else if (reorder) cat else "$cat · ${programmes[cat]}",
                                        on && !gone, { toggle(cat) },
                                        modifier = (if (offset + i == 0) Modifier.focusRequester(first) else Modifier)
                                            .then(if (reorder) Modifier.animatePlacement() else Modifier)
                                            .alpha(if (gone) 0.55f else 1f)
                                            .then(
                                                if (!reorder) Modifier
                                                else Modifier
                                                    .onPreviewKeyEvent { e ->
                                                        if (moving != cat) return@onPreviewKeyEvent false
                                                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                                                        // Still holding the OK that picked it up: its repeats don't drop it.
                                                        if (e.nativeKeyEvent.repeatCount > 0) return@onPreviewKeyEvent true
                                                        when (e.key) {
                                                            Key.DirectionLeft -> move(cat, -1)
                                                            Key.DirectionRight -> move(cat, 1)
                                                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Back -> moving = null
                                                            else -> {}
                                                        }
                                                        true
                                                    }
                                                    .longPress { moving = cat },
                                            ),
                                        icon = if (isMoving) Icons.Filled.SwapHoriz else if (on) Icons.Filled.Check else null,
                                        moving = isMoving,
                                    )
                                }
                            }
                        }
                    }
                }
                if (mine.isNotEmpty()) Section(
                    stringResource(CoreR.string.fav_cats_mine, mine.size), mine, 0,
                    hint = stringResource(if (moving != null) CoreR.string.fav_cats_moving else CoreR.string.fav_cats_reorder_hint), reorder = true,
                )
                if (found.isNotEmpty()) Section(stringResource(CoreR.string.fav_cats_all), found, mine.size)
                else if (rest.isNotEmpty()) Text(stringResource(CoreR.string.fav_cats_no_match), style = Theme.type.body, color = Theme.colors.textDim)
            }
        }
        // Pinned under the list: Save keeps the picks, Cancel drops them.
        val close = LocalPanelClose.current ?: onDismiss
        Row(Modifier.fillMaxWidth().padding(bottom = 48.px), horizontalArrangement = Arrangement.spacedBy(16.px)) {
            if (user.profile.favCats.isNotEmpty()) DangerButton(stringResource(CoreR.string.fav_cats_clear), { clearing = true }, Icons.Outlined.DeleteSweep)
            Spacer(Modifier.weight(1f))
            CancelButton(stringResource(CoreR.string.cancel), close, Icons.Filled.Close)
            ActionButton(stringResource(CoreR.string.save), { container.user.setFavouriteCategories(draft); close() }, Icons.Filled.Check)
        }
        if (clearing) ConfirmDialog(
            title = stringResource(CoreR.string.fav_cats_clear), message = stringResource(CoreR.string.fav_cats_clear_message),
            confirm = stringResource(CoreR.string.fav_cats_clear), dismiss = stringResource(CoreR.string.cancel), danger = true,
            onConfirm = { clearing = false; container.user.setFavouriteCategories(emptyList()); close() },
            onDismiss = { clearing = false },
        )
      }
    }
}
