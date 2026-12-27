package tv.receivarr.app.core.player

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Crop169
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PictureInPicture
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.ui.graphics.vector.ImageVector

/** The layout's picture, for the menus that pick one. */
val MvLayout.icon: ImageVector
    get() = when (this) {
        MvLayout.SINGLE -> Icons.Outlined.Crop169
        MvLayout.PIP -> Icons.Outlined.PictureInPicture
        MvLayout.ROW -> Icons.Outlined.ViewColumn
        MvLayout.COLUMN -> Icons.Outlined.ViewAgenda
        MvLayout.GRID -> Icons.Outlined.GridView
    }
