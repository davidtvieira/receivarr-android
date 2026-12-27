package tv.receivarr.app.core.player

import tv.receivarr.core.R

val MvLayout.label: Int
    get() = when (this) {
        MvLayout.SINGLE -> R.string.mv_single
        MvLayout.PIP -> R.string.mv_pip
        MvLayout.ROW -> R.string.mv_row
        MvLayout.COLUMN -> R.string.mv_column
        MvLayout.GRID -> R.string.mv_grid
    }
