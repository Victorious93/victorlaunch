package com.victorious.launch.core.launcher

/**
 * Height cap for popup menus (long-press menus) so the last row never sits under the
 * status bar or the navigation buttons. Material3's DropdownMenu measures its content
 * against the whole popup window and only then clamps the position, so a long menu runs
 * past the bottom of the screen. Capping the height makes it scroll inside the visible area.
 */
object MenuFit {
    /** Material3 keeps a menu this far from the popup window's top and bottom edges. */
    const val POPUP_EDGE_MARGIN_DP = 48f

    /** Never shrink a menu below this, even on a tiny or split screen; it scrolls instead. */
    const val MIN_HEIGHT_DP = 160f

    /**
     * [screenHeightDp] may or may not include the system bars (it does for apps targeting
     * Android 15 on Android 15, and not before). Subtracting the insets either way can only
     * make the cap smaller, never let the menu overlap a bar.
     */
    fun maxHeightDp(screenHeightDp: Float, topInsetDp: Float, bottomInsetDp: Float): Float {
        val visible = screenHeightDp - topInsetDp.coerceAtLeast(0f) - bottomInsetDp.coerceAtLeast(0f)
        return (visible - 2 * POPUP_EDGE_MARGIN_DP).coerceAtLeast(MIN_HEIGHT_DP)
    }
}
