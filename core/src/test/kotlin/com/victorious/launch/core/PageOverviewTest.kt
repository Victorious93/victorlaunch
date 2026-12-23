package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.core.launcher.PageOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageOverviewTest {
    private fun app(pkg: String, page: Int) = WorkspaceItem(packageName = pkg, x = 0, y = 0, page = page)

    // Pages: 0 = a, 1 = empty, 2 = c.
    private val items = listOf(app("a", 0), app("c", 2))

    @Test
    fun countsItemPagesPlusExtrasAndStoresThem() {
        val s = PageOverview.state(items, HomeLayoutConfig(extraPages = 2, mainPage = 9))
        assertEquals(5, s.pageCount)
        assertEquals(4, s.mainPage) // clamped to the last page
        val c = HomeLayoutConfig(mainPage = 2, extraPages = 1)
        assertEquals(c, HomeLayoutConfig.decode(c.encode()))
        assertEquals(0, HomeLayoutConfig.decode("").mainPage)
        assertEquals(PageOverview.MAX_PAGES - 1, HomeLayoutConfig(extraPages = 999).clamped().extraPages)
    }

    @Test
    fun addStopsAtTheLimit() {
        val s = PageOverview.state(items, HomeLayoutConfig())
        assertEquals(4, PageOverview.add(s).pageCount)
        val full = PageOverview.State(items, PageOverview.MAX_PAGES, 0)
        assertFalse(PageOverview.canAdd(full))
        assertEquals(full, PageOverview.add(full))
    }

    @Test
    fun swapMovesContentAndTheMainPageFollows() {
        val s = PageOverview.state(items, HomeLayoutConfig(mainPage = 0))
        val t = PageOverview.swap(s, 0, 1)
        assertEquals(1, t.items.first { it.packageName == "a" }.page)
        assertEquals(1, t.mainPage)
        assertEquals(3, t.pageCount)
        // Moving the last page's content forward keeps the page count with an extra empty page.
        val u = PageOverview.swap(s, 2, 1)
        assertEquals(1, u.items.first { it.packageName == "c" }.page)
        assertEquals(3, u.pageCount)
        assertEquals(1, u.extraPages)
        assertEquals(s, PageOverview.swap(s, 0, 7))
    }

    @Test
    fun deleteOnlyEmptyPagesAndUndoPutsItBack() {
        val s = PageOverview.state(items, HomeLayoutConfig(mainPage = 2))
        assertNull(PageOverview.deleteEmpty(s, 0))
        val d = PageOverview.deleteEmpty(s, 1)!!
        assertEquals(2, d.pageCount)
        assertEquals(1, d.items.first { it.packageName == "c" }.page)
        assertEquals(1, d.mainPage)
        val back = PageOverview.restoreEmpty(d, 1, s.mainPage)
        assertEquals(s.items.toSet(), back.items.toSet())
        assertEquals(3, back.pageCount)
        assertEquals(2, back.mainPage)
        // The only page can't go, and a deleted main page falls back to the first.
        assertNull(PageOverview.deleteEmpty(PageOverview.State(emptyList(), 0, 0), 0))
        val e = PageOverview.deleteEmpty(PageOverview.state(items, HomeLayoutConfig(mainPage = 1)), 1)!!
        assertEquals(0, e.mainPage)
        assertTrue(PageOverview.isEmpty(s, 1))
    }

    @Test
    fun trailingExtraPagesCanBeDeleted() {
        val s = PageOverview.state(items, HomeLayoutConfig(extraPages = 2))
        val d = PageOverview.deleteEmpty(s, 4)!!
        assertEquals(4, d.pageCount)
        assertEquals(1, d.extraPages)
        assertEquals(2, PageOverview.pagerIndex(1))
    }
}
