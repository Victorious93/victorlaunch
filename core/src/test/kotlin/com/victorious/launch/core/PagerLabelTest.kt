package com.victorious.launch.core

import com.victorious.launch.core.launcher.PageOverview
import org.junit.Assert.assertEquals
import org.junit.Test

class PagerLabelTest {
    @Test
    fun fleetPageSaysHowToGetHome() {
        assertEquals("Fleet · swipe left for home", PageOverview.pagerLabel(0, 1))
    }

    @Test
    fun homePagesAreCountedWithoutTheFleetPage() {
        assertEquals("Home 1 of 1 · tap for pages", PageOverview.pagerLabel(1, 1))
        assertEquals("Home 2 of 3 · tap for pages", PageOverview.pagerLabel(2, 3))
    }
}
