package tv.receivarr.app.ui.player

import tv.receivarr.app.core.player.LiveBadge
import tv.receivarr.app.core.ui.streamPills
import tv.receivarr.app.core.ui.hhmm
import tv.receivarr.core.R as CoreR
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import java.util.Locale
import tv.receivarr.app.core.model.Channel
import tv.receivarr.app.core.model.StreamInfo
import tv.receivarr.app.ui.components.ChannelLogo
import tv.receivarr.app.ui.components.Pill
import tv.receivarr.app.ui.theme.Theme
import tv.receivarr.app.ui.theme.px

/**
 * The channel above the title: number, logo, an icon when it has catch-up, the live / not live / replay marker, where OK on the
 * bar would go while its marker is moved ([scrubAt]) and what the source carries. Fixed height, so nothing moves when the details arrive.
 */
@Composable
internal fun ChannelLine(channel: Channel, badge: LiveBadge, scrubAt: Long?, info: StreamInfo?, modifier: Modifier = Modifier) {
    val c = Theme.colors
    Row(
        modifier.height(64.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.px),
    ) {
        Text("${channel.num}", style = Theme.type.h3, color = c.textDim)
        ChannelLogo(channel, Modifier.size(112.px, 64.px), initialsStyle = Theme.type.body, nameFallback = true)
        if (channel.archiveDays > 0) Icon(Icons.Outlined.History, pluralStringResource(CoreR.plurals.player_catchup_days, channel.archiveDays, channel.archiveDays), Modifier.size(32.px), tint = c.textDim)
        when (badge) {
            LiveBadge.LIVE -> Pill(stringResource(CoreR.string.pill_live), c.danger, Color(0xFFFBFBFC))
            LiveBadge.REWOUND -> Pill(stringResource(CoreR.string.pill_rewound), c.accent, c.onAccent)
            LiveBadge.REPLAY -> Pill(stringResource(CoreR.string.pill_replay), c.accent, c.onAccent)
        }
        scrubAt?.let { Pill("→ " + hhmm(it), c.warning, Color(0xFF18181B)) }
        streamPills(info).forEach { Pill(it, c.tint, c.textDim) }
    }
}
