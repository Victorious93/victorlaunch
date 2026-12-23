package com.victorious.launch.core.launcher

/**
 * Infinite scroll (Nova): a swipe past the last home page lands on the first one. The Fleet
 * dashboard sits left of the first home page, so the wrap only goes last to first.
 */
object InfiniteScroll {
    /**
     * The page to jump to after a swipe, or null to leave paging to the pager.
     * [dragX] is the swipe's horizontal distance (negative means toward the next page).
     */
    fun wrapTarget(
        enabled: Boolean,
        startPage: Int,
        currentPage: Int,
        lastPage: Int,
        firstHomePage: Int,
        dragX: Float,
        threshold: Float,
    ): Int? {
        if (!enabled || lastPage <= firstHomePage) return null
        val stayedOnLast = startPage == lastPage && currentPage == lastPage
        return if (stayedOnLast && dragX <= -threshold) firstHomePage else null
    }

    /** "Next page" from a gesture: wraps to [firstHomePage] from the last page when enabled. */
    fun nextPage(enabled: Boolean, currentPage: Int, lastPage: Int, firstHomePage: Int): Int =
        when {
            currentPage < lastPage -> currentPage + 1
            enabled && lastPage > firstHomePage -> firstHomePage
            else -> currentPage
        }
}
