package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WidgetStacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStacksTest {
    private val widget = WorkspaceItem(packageName = "", x = 0, y = 0, kind = WorkspaceItem.KIND_WIDGET, widgetId = 10, spanX = 2, spanY = 2)
    private val app = WorkspaceItem(packageName = "a.b", x = 2, y = 0)
    private val id = widget.itemId()

    @Test
    fun plainWidgetIsAStackOfOne() {
        assertEquals(listOf(10), WidgetStacks.ids(widget))
        assertFalse(WidgetStacks.isStack(widget))
        assertTrue(WidgetStacks.ids(app).isEmpty())
    }

    @Test
    fun addKeepsIdAndOrder() {
        val two = WidgetStacks.add(listOf(widget, app), id, 11)
        val three = WidgetStacks.add(two, id, 12)
        val s = three.first()
        assertEquals(id, s.itemId())
        assertEquals(listOf(10, 11, 12), WidgetStacks.ids(s))
        assertEquals(three, WidgetStacks.add(three, id, 11))
        assertEquals(app, three[1])
    }

    @Test
    fun addStopsAtMax() {
        var list = listOf(widget)
        for (n in 11..30) list = WidgetStacks.add(list, id, n)
        assertEquals(WidgetStacks.MAX_SIZE, WidgetStacks.ids(list.first()).size)
        assertFalse(WidgetStacks.canAdd(list.first()))
    }

    @Test
    fun removePromotesNextAndDropsLast() {
        val stack = WidgetStacks.add(WidgetStacks.add(listOf(widget), id, 11), id, 12)
        val (a, foundA) = WidgetStacks.remove(stack, id, 10)
        assertTrue(foundA)
        assertEquals(listOf(11, 12), WidgetStacks.ids(a.first()))
        val newId = a.first().itemId()
        val (b, _) = WidgetStacks.remove(a, newId, 12)
        assertEquals(listOf(11), WidgetStacks.ids(b.first()))
        val (c, foundC) = WidgetStacks.remove(b, newId, 11)
        assertTrue(foundC)
        assertTrue(c.isEmpty())
        val (d, foundD) = WidgetStacks.remove(stack, id, 99)
        assertFalse(foundD)
        assertEquals(stack, d)
    }

    @Test
    fun bringToFront() {
        val stack = WidgetStacks.add(WidgetStacks.add(listOf(widget), id, 11), id, 12)
        val front = WidgetStacks.bringToFront(stack, id, 12)
        assertEquals(listOf(12, 10, 11), WidgetStacks.ids(front.first()))
    }
}
