package com.victorious.launch.core

import com.victorious.launch.core.launcher.PageOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PagerLabelTest {
    @Test
    fun noPageSitsLeftOfHome() {
        assertEquals(0, PageOverview.LEADING_PAGES)
        assertEquals(0, PageOverview.pagerIndex(0))
    }

    @Test
    fun homePagesAreCountedFromOne() {
        assertEquals("Home 1 of 1 · tap for pages", PageOverview.pagerLabel(0, 1))
        assertEquals("Home 2 of 3 · tap for pages", PageOverview.pagerLabel(1, 3))
    }

    @Test
    fun savedJumpTargetsKeepTheirHomePage() {
        // Saved targets count home pages from 1, as before; 0 was the Fleet page.
        assertEquals(0, PageOverview.jumpPagerIndex(1))
        assertEquals(2, PageOverview.jumpPagerIndex(3))
        assertNull(PageOverview.jumpPagerIndex(0))
    }
}
