package com.victorious.launch.core

import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WidgetGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGridTest {
    private fun app(pkg: String, page: Int = 0) = WorkspaceItem(packageName = pkg, x = 0, y = 0, page = page)

    private fun widget(id: Int, sx: Int = 2, sy: Int = 2, page: Int = 0) =
        WorkspaceItem(packageName = "", x = 0, y = 0, kind = WorkspaceItem.KIND_WIDGET, page = page, widgetId = id, spanX = sx, spanY = sy)

    @Test
    fun flowPutsATallWidgetBandBelowIt() {
        val items = listOf(widget(1, 2, 2), app("a"), app("b"), app("c"), app("d"))
        val laid = WidgetGrid.flow(items, 4)
        assertEquals(0 to 0, laid[0].x to laid[0].y)
        assertEquals(2 to 0, laid[1].x to laid[1].y)
        assertEquals(3 to 0, laid[2].x to laid[2].y)
        // The band is 2 rows tall, so the next icons start below the widget.
        assertEquals(0 to 2, laid[3].x to laid[3].y)
        assertEquals(1 to 2, laid[4].x to laid[4].y)
    }

    @Test
    fun moveToFreeCellFixesThePageAndKeepsOthers() {
        val items = listOf(widget(1, 2, 1), app("a"), app("b"))
        val next = WidgetGrid.moveTo(items, "widget-1", 2, 3, columns = 4, rows = 5)
        assertTrue(WidgetGrid.isPositioned(next, 0))
        val w = next.first { it.kind == WorkspaceItem.KIND_WIDGET }
        assertEquals(2 to 3, w.x to w.y)
        val a = next.first { it.packageName == "a" }
        assertEquals(2 to 0, a.x to a.y)
        assertTrue(next.all { it.placed })
    }

    @Test
    fun moveOntoAnotherItemIsRefused() {
        val items = listOf(widget(1, 2, 1), app("a"), app("b"))
        val next = WidgetGrid.moveTo(items, "widget-1", 2, 0, columns = 4, rows = 5)
        assertEquals(items, next)
    }

    @Test
    fun moveOutsideTheGridIsRefused() {
        val items = listOf(widget(1, 2, 1))
        assertEquals(items, WidgetGrid.moveTo(items, "widget-1", 3, 0, columns = 4, rows = 5))
        assertEquals(items, WidgetGrid.moveTo(items, "widget-1", 0, 5, columns = 4, rows = 5))
    }

    @Test
    fun dropCellSnapsAndStaysInside() {
        assertEquals(1 to 1, WidgetGrid.dropCell(0, 0, 95f, 100f, 100f, 100f, 2, 1, 4, 5))
        assertEquals(2 to 4, WidgetGrid.dropCell(0, 0, 900f, 900f, 100f, 100f, 2, 1, 4, 5))
        assertEquals(0 to 0, WidgetGrid.dropCell(1, 1, -500f, -500f, 100f, 100f, 2, 1, 4, 5))
    }

    @Test
    fun resizeFromRightAndBottomGrowsInCells() {
        val start = WidgetGrid.Rect(0, 0, 2, 1)
        val limits = WidgetGrid.Limits(1, 1, 4, 5, true, true)
        val r = WidgetGrid.resizeByHandle(emptyList(), "widget-1", start, WidgetGrid.Handle.BOTTOM_RIGHT, 1, 2, limits, 4, 5)
        assertEquals(WidgetGrid.Rect(0, 0, 3, 3), r)
    }

    @Test
    fun resizeFromLeftMovesTheOriginAndKeepsTheRightEdge() {
        val start = WidgetGrid.Rect(1, 1, 2, 2)
        val limits = WidgetGrid.Limits(1, 1, 4, 5, true, true)
        val r = WidgetGrid.resizeByHandle(emptyList(), "widget-1", start, WidgetGrid.Handle.LEFT, -1, 0, limits, 4, 5)
        assertEquals(WidgetGrid.Rect(0, 1, 3, 2), r)
    }

    @Test
    fun resizeStopsAtProviderLimitsAndNeighbours() {
        val start = WidgetGrid.Rect(0, 0, 2, 1)
        val limits = WidgetGrid.Limits(2, 1, 3, 5, true, true)
        val capped = WidgetGrid.resizeByHandle(emptyList(), "widget-1", start, WidgetGrid.Handle.RIGHT, 3, 0, limits, 4, 5)
        assertEquals(3, capped.spanX)
        val shrunk = WidgetGrid.resizeByHandle(emptyList(), "widget-1", start, WidgetGrid.Handle.RIGHT, -3, 0, limits, 4, 5)
        assertEquals(2, shrunk.spanX)
        val neighbour = app("a").copy(x = 3, y = 0, placed = true)
        val me = widget(1, 2, 1).copy(placed = true)
        val blocked = WidgetGrid.resizeByHandle(listOf(me, neighbour), "widget-1", start, WidgetGrid.Handle.RIGHT, 2, 0, WidgetGrid.Limits(1, 1, 4, 5, true, true), 4, 5)
        assertEquals(3, blocked.spanX)
    }

    @Test
    fun resizeModeNoneKeepsTheSize() {
        val limits = WidgetGrid.limits(0, 0, 0, 0, 0, 80f, 80f, 12f, 4, 5, 2, 2)
        assertFalse(limits.horizontal)
        assertFalse(limits.vertical)
        val r = WidgetGrid.resizeByHandle(emptyList(), "w", WidgetGrid.Rect(0, 0, 2, 2), WidgetGrid.Handle.BOTTOM_RIGHT, 2, 2, limits, 4, 5)
        assertEquals(WidgetGrid.Rect(0, 0, 2, 2), r)
    }

    @Test
    fun limitsFollowMinimumResizeSize() {
        // A minimum of 180dp with 80dp cells and 12dp gaps is 3 cells.
        val limits = WidgetGrid.limits(3, 180, 40, 0, 0, 80f, 80f, 12f, 4, 5, 2, 1)
        assertEquals(3, limits.minSpanX)
        assertEquals(1, limits.minSpanY)
        assertEquals(4, limits.maxSpanX)
    }

    @Test
    fun horizontalOnlyIgnoresVerticalDrag() {
        val limits = WidgetGrid.limits(1, 0, 0, 0, 0, 80f, 80f, 12f, 4, 5, 2, 2)
        assertTrue(limits.horizontal)
        assertFalse(limits.vertical)
        val r = WidgetGrid.resizeByHandle(emptyList(), "w", WidgetGrid.Rect(0, 0, 2, 2), WidgetGrid.Handle.BOTTOM, 0, 2, limits, 4, 5)
        assertEquals(2, r.spanY)
    }

    @Test
    fun setRectRefusesOverlap() {
        val items = listOf(widget(1, 2, 1), app("a"))
        val placed = WidgetGrid.moveTo(items, "widget-1", 0, 2, 4, 5)
        val refused = WidgetGrid.setRect(placed, "widget-1", 2, 0, 2, 1, 4, 5)
        assertEquals(placed, refused)
        val ok = WidgetGrid.setRect(placed, "widget-1", 0, 2, 4, 2, 4, 5)
        val w = ok.first { it.kind == WorkspaceItem.KIND_WIDGET }
        assertEquals(4, w.spanX)
        assertEquals(2, w.spanY)
    }

    @Test
    fun newItemOnPositionedPageGetsAFreeCell() {
        val placed = WidgetGrid.moveTo(listOf(widget(1, 2, 2), app("a")), "widget-1", 0, 0, 4, 5)
        val withNew = placed + app("new")
        val settled = WidgetGrid.settle(withNew, 4, 5)
        assertTrue(settled.all { it.placed })
        val laid = WidgetGrid.layout(settled, 0, 4)
        val rects = laid.map { WidgetGrid.rectOf(it, 4) }
        for (i in rects.indices) for (j in i + 1 until rects.size) assertFalse(rects[i].overlaps(rects[j]))
    }

    @Test
    fun placedFlagSurvivesBackupRoundTripAndOldBackupsStillRead() {
        val placed = WidgetGrid.moveTo(listOf(widget(7, 2, 2), app("a")), "widget-7", 2, 2, 4, 5)
        val prefs = com.victorious.launch.core.backup.LauncherPreferences(workspace = placed)
        val text = ConfigBackupCodec.encode(prefs).toString()
        assertTrue(text.contains("\"placed\""))
        val decoded = ConfigBackupCodec.decode(text).workspace
        assertEquals(placed.map { Triple(it.x, it.y, it.placed) }, decoded.map { Triple(it.x, it.y, it.placed) })

        val old = """{"schemaVersion":1,"workspace":[{"packageName":"a","x":1,"y":2,"kind":"app","page":0,"spanX":1,"spanY":1}]}"""
        val oldItems = ConfigBackupCodec.decode(old).workspace
        assertEquals(1, oldItems.size)
        assertFalse(oldItems[0].placed)
        assertEquals(1 to 2, oldItems[0].x to oldItems[0].y)
    }
}
