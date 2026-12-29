package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.WorkspaceItem

/**
 * Page overview (Nova's): add a page, delete an empty one, reorder pages and pick the main page.
 * Pages here are home pages, counted from 0; the pager adds the Fleet dashboard in front.
 *
 * Home pages are normally as many as the highest page holding an item, plus one. Empty pages you
 * add at the end are kept in [HomeLayoutConfig.extraPages], so they don't vanish when saved.
 */
object PageOverview {
    /** Home pages never go past 32, the most a backup or `layout.set` accepts. */
    const val MAX_PAGES = 32

    data class State(val items: List<WorkspaceItem>, val extraPages: Int, val mainPage: Int) {
        val pageCount: Int get() = (WorkspacePages.pageCount(items) + extraPages).coerceIn(1, MAX_PAGES)
    }

    fun state(items: List<WorkspaceItem>, look: HomeLayoutConfig): State {
        val s = State(items, look.extraPages, 0)
        return s.copy(mainPage = look.mainPage.coerceIn(0, s.pageCount - 1))
    }

    fun isEmpty(s: State, page: Int): Boolean = s.items.none { it.page == page }

    fun canAdd(s: State): Boolean = s.pageCount < MAX_PAGES

    /** One more empty page at the end. */
    fun add(s: State): State = if (!canAdd(s)) s else s.copy(extraPages = s.extraPages + 1)

    /**
     * Swaps two pages' contents. The main page follows its content, so the page you start on
     * stays the same page of apps.
     */
    fun swap(s: State, a: Int, b: Int): State {
        val n = s.pageCount
        if (a == b || a !in 0 until n || b !in 0 until n) return s
        val moved =
            s.items.map {
                when (it.page) {
                    a -> it.copy(page = b)
                    b -> it.copy(page = a)
                    else -> it
                }
            }
        val main =
            when (s.mainPage) {
                a -> b
                b -> a
                else -> s.mainPage
            }
        return fixExtras(s, moved).copy(mainPage = main)
    }

    /**
     * Deletes an empty page; later pages move down one. Null if the page holds anything or is the
     * only page. A main page that was deleted falls back to the first page.
     */
    fun deleteEmpty(s: State, page: Int): State? {
        if (s.pageCount <= 1 || page !in 0 until s.pageCount || !isEmpty(s, page)) return null
        val shifted = s.items.map { if (it.page > page) it.copy(page = it.page - 1) else it }
        val main =
            when {
                s.mainPage == page -> 0
                s.mainPage > page -> s.mainPage - 1
                else -> s.mainPage
            }
        val total = s.pageCount - 1
        val extras = (total - WorkspacePages.pageCount(shifted)).coerceAtLeast(0)
        return State(shifted, extras, main.coerceIn(0, total - 1))
    }

    /** Undo for [deleteEmpty]: put back an empty page at [page]. */
    fun restoreEmpty(after: State, page: Int, mainPage: Int): State {
        val shifted = after.items.map { if (it.page >= page) it.copy(page = it.page + 1) else it }
        val total = (after.pageCount + 1).coerceAtMost(MAX_PAGES)
        val extras = (total - WorkspacePages.pageCount(shifted)).coerceAtLeast(0)
        return State(shifted, extras, mainPage.coerceIn(0, total - 1))
    }

    fun setMain(s: State, page: Int): State = if (page in 0 until s.pageCount) s.copy(mainPage = page) else s

    /**
     * Pages in the pager before the first home page: the widget page (pager page 0). The Fleet
     * dashboard used to sit there; it now opens from the Fleet apps button on home.
     */
    const val LEADING_PAGES = 1

    /** Pager index of a home page (0-based home page). */
    fun pagerIndex(homePage: Int): Int = homePage + LEADING_PAGES

    /**
     * Where a Jump to a page binding goes. Saved targets count home pages from 1, as on the page
     * dots; 0 was the Fleet dashboard and now means the Fleet apps screen, so it returns null.
     */
    fun jumpPagerIndex(target: Int): Int? = if (target <= 0) null else pagerIndex(target - 1)

    /** The line above the dock. */
    fun pagerLabel(pagerPage: Int, homePages: Int): String =
        if (pagerPage < LEADING_PAGES) "Widgets · swipe left for home"
        else "Home ${pagerPage - LEADING_PAGES + 1} of $homePages · tap for pages"

    // Keep the same total page count after a move: extras fill what the items no longer reach.
    private fun fixExtras(s: State, moved: List<WorkspaceItem>): State {
        val total = s.pageCount
        return s.copy(items = moved, extraPages = (total - WorkspacePages.pageCount(moved)).coerceAtLeast(0))
    }
}
