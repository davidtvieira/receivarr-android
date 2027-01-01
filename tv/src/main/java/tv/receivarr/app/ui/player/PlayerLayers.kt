package tv.receivarr.app.ui.player

import tv.receivarr.app.core.player.isOnLive
import tv.receivarr.app.core.player.isOnScreen
import tv.receivarr.core.R as CoreR
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import tv.receivarr.app.core.data.TvData
import tv.receivarr.app.core.data.UserData
import tv.receivarr.app.core.model.Airing
import tv.receivarr.app.core.player.PlayStatus
import tv.receivarr.app.core.player.PlaybackState
import tv.receivarr.app.ui.appContainer
import tv.receivarr.app.core.ui.ActionButton
import tv.receivarr.app.ui.components.ErrorCard
import tv.receivarr.app.ui.components.Spinner
import tv.receivarr.app.core.ui.resolve
import tv.receivarr.app.ui.details.ProgrammeDialog
import tv.receivarr.app.ui.details.RecordActions
import tv.receivarr.app.core.model.state
import tv.receivarr.app.ui.theme.Radii
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.core.ui.motion
import tv.receivarr.app.ui.theme.px

/** The spinner while starting or reconnecting; a card with Retry when it failed. */
@Composable
internal fun StatusLayer(status: PlayStatus, onRetry: () -> Unit, retryButton: FocusRequester, modifier: Modifier = Modifier) {
    when (status) {
        PlayStatus.Connecting, is PlayStatus.Reconnecting -> Column(
            modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.px),
        ) {
            // Connecting and reconnecting alike: the animation alone.
            Spinner(size = 96)
        }
        is PlayStatus.Failed -> ErrorCard(
            status.message.resolve(), status.reason, modifier,
            actions = if (status.final) null else {
                { ActionButton(stringResource(CoreR.string.retry), onRetry, icon = Icons.Outlined.Refresh, modifier = Modifier.focusRequester(retryButton)) }
            },
        )
        else -> Unit
    }
}

/** A programme's details, opened over the player; watching or replaying returns to the picture. */
@Composable
internal fun PlayerDetails(
    ui: PlayerUi,
    /** The main player's. */
    state: PlaybackState,
    /** The screen being heard: the same, or one of Multiview's others. */
    shown: PlaybackState,
) {
    val container = appContainer
    val playback = container.playback
    val multiview = container.multiview
    val config by container.session.config.collectAsState()
    val airing = ui.details ?: return
    val channel = airing.channel
    val here = channel.id == shown.channel?.id
    // Leaving the details brings nothing up: opened with Right it was the picture, from the
    // controls or the channel list those are still there.
    fun backToPrevious() {
        ui.touch()
        if (!ui.overlay && !ui.panel) ui.picture.requestFocus()
    }
    fun toPicture() {
        ui.closePanel()
        ui.picture.requestFocus()
    }
    val screens by multiview.state.collectAsState()
    ProgrammeDialog(
        airing = airing,
        watching = isOnScreen(airing, state, screens, System.currentTimeMillis()),
        onLive = isOnLive(channel, state, screens),
        catchup = config.catchup,
        // Watching it already (live): just close; rewound: back to live; another channel: tune it.
        onWatch = {
            ui.details = null
            when {
                !here -> {
                    if (screens.active > 0) multiview.place(screens.active, channel) else playback.play(channel, container.tv.data.value.channels)
                    toPicture()
                }
                shown.replayFrom != null -> playback.goLive()
            }
            // Already on it: back to what was there. Only a return to live shows the banner.
            if (here && shown.replayFrom != null) ui.showOverlay() else backToPrevious()
        },
        onReplay = { offset ->
            ui.details = null
            // Only the main screen can go back in time.
            multiview.setActive(0)
            playback.replay(channel, airing.programme, offset)
            toPicture()
            ui.showOverlay()
        },
        onDismiss = { ui.details = null; backToPrevious() },
        extraActions = { RecordActions(airing, airing.state(System.currentTimeMillis(), config.catchup)) },
    )
}

/** The channel list, sliding in from the left. */
@Composable
internal fun BoxScope.PlayerChannelList(ui: PlayerUi, tv: TvData, user: UserData, current: String?, now: Long) {
    val playback = appContainer.playback
    val multiview = appContainer.multiview
    AnimatedVisibility(
        ui.panel, Modifier.align(Alignment.CenterStart),
        enter = slideInHorizontally(motion()) { -it } + fadeIn(motion()), exit = slideOutHorizontally(motion()) { -it } + fadeOut(motion()),
    ) {
        ChannelPanel(
            channels = tv.channels,
            data = tv,
            recents = user.recents,
            favourites = user.profile.favs.toSet(),
            current = current,
            now = now,
            startCategory = ui.panelCategory,
            onCategoryUsed = { ui.panelCategory = it },
            categoriesOpen = ui.panelCategories,
            onCategoriesOpen = { ui.panelCategories = it },
            programmesOf = ui.panelProgrammes,
            onProgrammesOf = { ui.panelProgrammes = it },
            onOpenProgramme = { ch, p -> ui.details = Airing(ch, p) },
            onTune = { ch, order ->
                val active = multiview.state.value.active
                if (active > 0) multiview.place(active, ch) else playback.play(ch, order)
                // Picked: back to the picture.
                ui.closePanel()
                ui.picture.requestFocus()
            },
        )
    }
}

/** The channel number typed so far, top right. */
@Composable
internal fun BoxScope.TypedNumber(typed: String) {
    if (typed.isEmpty()) return
    Text(
        stringResource(CoreR.string.player_channel_typing, typed),
        style = Theme.type.h2, color = Theme.colors.text,
        modifier = Modifier.align(Alignment.TopEnd).padding(48.px)
            .background(Theme.colors.surface.copy(alpha = 0.9f), Radii.card).padding(20.px),
    )
}
