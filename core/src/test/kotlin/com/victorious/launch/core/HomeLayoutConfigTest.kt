package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.core.launcher.WorkspacePages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutConfigTest {
    @Test
    fun roundTripsAndDefaults() {
        val c = HomeLayoutConfig(dockIcons = 6, dockRows = 2, dockSwipeUp = true, iconScalePct = 120,
            showLabels = false, labelSizeSp = 13, homeRows = 6, drawerColumns = 5, drawerRows = 7)
        assertEquals(c, HomeLayoutConfig.decode(c.encode()))
        assertEquals(HomeLayoutConfig(), HomeLayoutConfig.decode(null))
        assertEquals(HomeLayoutConfig(), HomeLayoutConfig.decode("garbage;dockIcons=abc"))
    }

    @Test
    fun dockStyleRoundTripsAndClamps() {
        val c = HomeLayoutConfig(dockBackground = false, dockRadiusDp = 12, dockOpacityPct = 40, dockLabels = false, dockWidgetDp = 120)
        assertEquals(c, HomeLayoutConfig.decode(c.encode()))
        val old = HomeLayoutConfig.decode("dockIcons=5;showLabels=true")
        assertTrue(old.dockBackground)
        assertEquals(28, old.dockRadiusDp)
        assertTrue(old.dockLabelsShown)
        assertFalse(HomeLayoutConfig(showLabels = false, dockLabels = true).dockLabelsShown)
        val x = HomeLayoutConfig.decode("dockRadiusDp=99;dockOpacityPct=-5;dockWidgetDp=9")
        assertEquals(40, x.dockRadiusDp)
        assertEquals(0, x.dockOpacityPct)
        assertEquals(56, x.dockWidgetDp)
    }

    @Test
    fun clampsOutOfRange() {
        val c = HomeLayoutConfig.decode("dockIcons=99;dockRows=0;iconScalePct=10;labelSizeSp=40;homeRows=1;drawerColumns=12;drawerRows=1")
        assertEquals(7, c.dockIcons)
        assertEquals(1, c.dockRows)
        assertEquals(70, c.iconScalePct)
        assertEquals(16, c.labelSizeSp)
        assertEquals(3, c.homeRows)
        assertEquals(7, c.drawerColumns)
        assertEquals(4, c.drawerRows)
    }

    @Test
    fun dockRowsAndCapacity() {
        val c = HomeLayoutConfig(dockIcons = 3, dockRows = 2)
        val pk = (1..8).map { "p.$it" }
        assertEquals(listOf(listOf("p.1", "p.2", "p.3"), listOf("p.4", "p.5", "p.6")), c.dockRowsOf(pk))
        assertEquals(listOf("p.2", "p.3", "p.4", "p.5", "p.6", "p.7"), c.pinToDock(pk.take(6), "p.7"))
        assertEquals(pk.take(3), c.pinToDock(pk.take(3), "p.2"))
        assertEquals(listOf("a.b", "c.d"), HomeLayoutConfig().pinToDock(listOf("a.b"), "c.d"))
    }

    @Test
    fun iconScaling() {
        assertEquals(52, HomeLayoutConfig().iconDp(52))
        assertEquals(62, HomeLayoutConfig(iconScalePct = 120).iconDp(52))
        assertEquals(36, HomeLayoutConfig(iconScalePct = 70).iconDp(52))
        assertFalse(HomeLayoutConfig(showLabels = false).showLabels)
    }

    @Test
    fun pinAppRespectsRows() {
        val full = (0 until 3).flatMap { y -> (0 until 4).map { x -> WorkspaceItem("p.$x$y", x, y) } }
        val out = WorkspacePages.pinApp(full, "n.ew", columns = 4, rows = 3)
        val added = out.last()
        assertEquals(1, added.page)
        assertTrue(added.x == 0 && added.y == 0)
        assertEquals(0, WorkspacePages.pinApp(full, "n.ew", columns = 4, rows = 4).last().page)
    }

    @Test
    fun layoutLockRoundTripsAndDefaultsOff() {
        assertEquals(false, HomeLayoutConfig().layoutLocked)
        assertEquals(false, HomeLayoutConfig.decode("dockIcons=5").layoutLocked)
        val locked = HomeLayoutConfig(layoutLocked = true)
        assertEquals(true, HomeLayoutConfig.decode(locked.encode()).layoutLocked)
        assertEquals(false, HomeLayoutConfig.decode("layoutLocked=yes").layoutLocked)
    }

    @Test
    fun mostUsedRowIsOnByDefaultAndRoundTrips() {
        assertEquals(true, HomeLayoutConfig().drawerMostUsed)
        assertEquals(false, HomeLayoutConfig.decode(HomeLayoutConfig(drawerMostUsed = false).encode()).drawerMostUsed)
    }

    @Test
    fun dockPagesRoundTripsClampsAndDefaultsForOldConfigs() {
        assertEquals(1, HomeLayoutConfig().dockPages)
        assertEquals(1, HomeLayoutConfig.decode("dockIcons=5;dockRows=1").dockPages)
        val c = HomeLayoutConfig(dockIcons = 6, dockRows = 2, dockPages = 4)
        assertEquals(c, HomeLayoutConfig.decode(c.encode()))
        assertEquals(12, c.dockPageCapacity)
        assertEquals(48, c.dockCapacity)
        assertEquals(1, HomeLayoutConfig.decode("dockPages=0").dockPages)
        assertEquals(5, HomeLayoutConfig.decode("dockPages=99").dockPages)
    }

    @Test
    fun dockPagesOfSlicesAppsAcrossSwipeablePages() {
        val c = HomeLayoutConfig(dockIcons = 5, dockRows = 1, dockPages = 3)
        val pk = (1..12).map { "p.$it" }
        val pages = c.dockPagesOf(pk)
        assertEquals(3, pages.size)
        assertEquals(listOf(listOf("p.1", "p.2", "p.3", "p.4", "p.5")), pages[0])
        assertEquals(listOf(listOf("p.6", "p.7", "p.8", "p.9", "p.10")), pages[1])
        assertEquals(listOf(listOf("p.11", "p.12")), pages[2])
        assertEquals(0, c.dockPageIndexOf(pk, "p.1"))
        assertEquals(1, c.dockPageIndexOf(pk, "p.6"))
        assertEquals(2, c.dockPageIndexOf(pk, "p.12"))
        assertEquals(null, c.dockPageIndexOf(pk, "p.99"))

        // Trailing empty pages are preserved when includeEmptyPages = true.
        val sparse = c.dockPagesOf(listOf("p.1", "p.2"))
        assertEquals(3, sparse.size)
        assertEquals(listOf(listOf("p.1", "p.2")), sparse[0])
        assertEquals(emptyList<List<String>>(), sparse[1])
        assertEquals(emptyList<List<String>>(), sparse[2])

        // Multi-row multi-page slicing.
        val grid = HomeLayoutConfig(dockIcons = 3, dockRows = 2, dockPages = 2)
        val gridPages = grid.dockPagesOf((1..15).map { "p.$it" })
        assertEquals(2, gridPages.size)
        assertEquals(listOf(listOf("p.1", "p.2", "p.3"), listOf("p.4", "p.5", "p.6")), gridPages[0])
        assertEquals(listOf(listOf("p.7", "p.8", "p.9"), listOf("p.10", "p.11", "p.12")), gridPages[1])
    }

    @Test
    fun dockIconMaxDpFitsThreeToSevenIconsOnNarrowScreensWithoutOverflow() {
        val c = HomeLayoutConfig()
        for (widthDp in listOf(304, 312, 360)) {
            for (slots in HomeLayoutConfig.DOCK_ICONS) {
                val pad = 2
                val maxIcon = c.dockIconMaxDp(widthDp, slots, cellHorizontalPaddingDp = pad)
                assertTrue("maxIcon=$maxIcon should be >= 24", maxIcon >= 24)
                assertTrue(
                    "$slots icons of ${maxIcon}dp + ${pad * 2}dp padding must fit in ${widthDp}dp",
                    slots * (maxIcon + pad * 2) <= widthDp,
                )
            }
        }
    }
}
