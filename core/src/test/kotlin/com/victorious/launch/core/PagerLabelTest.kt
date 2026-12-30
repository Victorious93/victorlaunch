package com.victorious.launch.core

import com.victorious.launch.core.launcher.PageOverview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PagerLabelTest {
    @Test
    fun theWidgetPageSitsLeftOfHome() {
        assertEquals(1, PageOverview.LEADING_PAGES)
        assertEquals(1, PageOverview.pagerIndex(0))
        assertEquals("Widgets · swipe left for home", PageOverview.pagerLabel(0, 1))
    }

    @Test
    fun homePagesAreCountedFromOne() {
        assertEquals("Home 1 of 1 · tap for pages", PageOverview.pagerLabel(1, 1))
        assertEquals("Home 2 of 3 · tap for pages", PageOverview.pagerLabel(2, 3))
    }

    @Test
    fun savedJumpTargetsKeepTheirHomePage() {
        // Saved targets count home pages from 1; 0 (the old Fleet page) opens the Fleet apps screen.
        assertEquals(1, PageOverview.jumpPagerIndex(1))
        assertEquals(3, PageOverview.jumpPagerIndex(3))
        assertNull(PageOverview.jumpPagerIndex(0))
    }
}
