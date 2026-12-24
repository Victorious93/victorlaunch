package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.FolderLock
import com.victorious.launch.core.launcher.HomeMoves
import com.victorious.launch.core.launcher.HomeMoves.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMovesTest {
    private val a = WorkspaceItem("a.a", 0, 0, page = 0)
    private val b = WorkspaceItem("a.b", 1, 0, page = 0)
    private val c = WorkspaceItem("a.c", 0, 0, page = 1)
    private val d = WorkspaceItem("a.d", 2, 0, page = 0)
    private val home = listOf(a, b, c, d)

    @Test
    fun leftAndRightSwapWithTheNeighbourOnTheSamePage() {
        assertEquals(listOf(b, a, c, d), HomeMoves.move(home, b.itemId(), Move.LEFT, 4))
        // c is on another page, so b's right neighbour on page 0 is d.
        assertEquals(listOf(a, d, c, b), HomeMoves.move(home, b.itemId(), Move.RIGHT, 4))
        assertEquals(home, HomeMoves.move(home, a.itemId(), Move.LEFT, 4))
        assertEquals(home, HomeMoves.move(home, d.itemId(), Move.RIGHT, 4))
    }

    @Test
    fun movingToAPageTakesAFreeCellAndGoesLastThere() {
        val out = HomeMoves.move(home, a.itemId(), Move.NEXT_PAGE, 4)
        val moved = out.single { it.packageName == "a.a" }
        assertEquals(1, moved.page)
        assertEquals(1 to 0, moved.x to moved.y)
        assertEquals(listOf("a.b", "a.c", "a.a", "a.d"), out.map { it.packageName })
    }

    @Test
    fun aFullPageOrALoneItemGoingToAnEmptyPageDoesNotMove() {
        val full = (0 until 4).map { x -> WorkspaceItem("p.$x", x, 0, page = 1) }
        val home2 = listOf(a) + full + b
        assertEquals(home2, HomeMoves.move(home2, a.itemId(), Move.NEXT_PAGE, 4, rows = 1))
        assertEquals(home, HomeMoves.move(home, c.itemId(), Move.NEXT_PAGE, 4))
        assertEquals(home, HomeMoves.move(home, a.itemId(), Move.PREV_PAGE, 4))
        assertTrue(Move.NEXT_PAGE !in HomeMoves.available(home, c.itemId(), 4))
        assertTrue(Move.PREV_PAGE in HomeMoves.available(home, c.itemId(), 4))
    }

    @Test
    fun aFolderKeepsItsLockKeyWhenItChangesPage() {
        val folder = WorkspaceItem("", 3, 0, kind = WorkspaceItem.KIND_FOLDER, page = 0, children = listOf("x", "y"))
        val key = FolderLock.key(folder)
        val out = HomeMoves.move(listOf(a, folder, c), folder.itemId(), Move.NEXT_PAGE, 4)
        val moved = out.single { it.kind == WorkspaceItem.KIND_FOLDER }
        assertEquals(1, moved.page)
        assertTrue(FolderLock.isLocked(moved, listOf(key)))
    }

    @Test
    fun widgetsMoveLikeIcons() {
        val w = WorkspaceItem("", 0, 1, kind = WorkspaceItem.KIND_WIDGET, page = 0, widgetId = 7, spanX = 2, spanY = 2)
        val list = listOf(a, w, b)
        assertEquals(listOf(w, a, b), HomeMoves.move(list, w.itemId(), Move.LEFT, 4))
        assertEquals(listOf(a, b, w), HomeMoves.move(list, w.itemId(), Move.RIGHT, 4))
        val next = HomeMoves.move(list, w.itemId(), Move.NEXT_PAGE, 4).single { it.kind == WorkspaceItem.KIND_WIDGET }
        assertEquals(1, next.page)
        assertEquals(2, next.spanX)
        assertEquals(7, next.widgetId)
    }
}
