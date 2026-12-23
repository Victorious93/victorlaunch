package com.victorious.launch.core.launcher

/** Wallpaper that moves with the home pages (Nova's wallpaper scrolling). */
object WallpaperScroll {
    /** Centred: where the wallpaper sits when scrolling is off or there is one page. */
    const val CENTER = 0.5f

    /**
     * The wallpaper's horizontal offset, 0 (left edge) to 1 (right edge), for a pager at
     * [position] (page plus fraction) of [pageCount] pages, the Fleet dashboard included.
     */
    fun offset(enabled: Boolean, position: Float, pageCount: Int): Float {
        if (!enabled || pageCount <= 1) return CENTER
        return (position / (pageCount - 1)).coerceIn(0f, 1f)
    }

    /** The step between pages that Android uses to size the scroll, or 0 with one page. */
    fun step(enabled: Boolean, pageCount: Int): Float = if (!enabled || pageCount <= 1) 0f else 1f / (pageCount - 1)
}
