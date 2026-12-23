package com.victorious.launch.core

import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.core.launcher.InfiniteScroll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class InfiniteScrollTest {
    @Test
    fun swipePastTheLastPageWrapsToTheFirstHomePage() {
        assertEquals(1, InfiniteScroll.wrapTarget(true, startPage = 3, currentPage = 3, lastPage = 3, firstHomePage = 1, dragX = -200f, threshold = 100f))
    }

    @Test
    fun noWrapWhenOffShortSwipeArrivingOrSinglePage() {
        assertNull(InfiniteScroll.wrapTarget(false, 3, 3, 3, 1, -200f, 100f))
        assertNull(InfiniteScroll.wrapTarget(true, 3, 3, 3, 1, -50f, 100f))
        assertNull(InfiniteScroll.wrapTarget(true, 2, 3, 3, 1, -200f, 100f))
        assertNull(InfiniteScroll.wrapTarget(true, 3, 3, 3, 1, 200f, 100f))
        assertNull(InfiniteScroll.wrapTarget(true, 1, 1, 1, 1, -200f, 100f))
    }

    @Test
    fun nextPageGestureWrapsOnlyWhenOn() {
        assertEquals(2, InfiniteScroll.nextPage(true, 1, 3, 1))
        assertEquals(1, InfiniteScroll.nextPage(true, 3, 3, 1))
        assertEquals(3, InfiniteScroll.nextPage(false, 3, 3, 1))
        assertEquals(1, InfiniteScroll.nextPage(true, 1, 1, 1))
    }

    @Test
    fun offByDefaultAndStored() {
        assertFalse(HomeLayoutConfig().infiniteScroll)
        val c = HomeLayoutConfig(infiniteScroll = true)
        assertEquals(c, HomeLayoutConfig.decode(c.encode()))
    }
}
