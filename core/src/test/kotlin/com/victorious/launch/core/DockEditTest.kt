package com.victorious.launch.core

import com.victorious.launch.core.launcher.DockEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockEditTest {
    private val dock = listOf("a.phone", "a.gone", "a.mail", "a.web")
    private val shown = setOf("a.phone", "a.mail", "a.web")

    @Test
    fun removeTakesOnlyThatApp() {
        assertEquals(listOf("a.phone", "a.gone", "a.web"), DockEdit.remove(dock, "a.mail"))
    }

    @Test
    fun moveStepsOverAppsTheDockDoesNotShow() {
        assertEquals(listOf("a.mail", "a.gone", "a.phone", "a.web"), DockEdit.move(dock, "a.phone", 1, shown))
        assertEquals(listOf("a.mail", "a.gone", "a.phone", "a.web"), DockEdit.move(dock, "a.mail", -1, shown))
        assertEquals(listOf("a.phone", "a.gone", "a.web", "a.mail"), DockEdit.move(dock, "a.mail", 1, shown))
    }

    @Test
    fun endsAndUnshownAppsDoNotMove() {
        assertEquals(dock, DockEdit.move(dock, "a.phone", -1, shown))
        assertEquals(dock, DockEdit.move(dock, "a.web", 1, shown))
        assertEquals(dock, DockEdit.move(dock, "a.gone", 1, shown))
        assertFalse(DockEdit.canMove(dock, "a.web", 1, shown))
        assertTrue(DockEdit.canMove(dock, "a.web", -1, shown))
    }

    @Test
    fun fullDockDropsUnshownEntriesBeforeShownApps() {
        val out = DockEdit.pin(dock, "a.maps", 4, shown)
        assertEquals(listOf("a.phone", "a.mail", "a.web", "a.maps"), out.dock)
        assertEquals(null, out.movedOut)
    }

    @Test
    fun fullDockNamesTheShownAppThatMovedOut() {
        val full = listOf("a.phone", "a.mail", "a.web")
        val out = DockEdit.pin(full, "a.maps", 3, shown)
        assertEquals(listOf("a.mail", "a.web", "a.maps"), out.dock)
        assertEquals("a.phone", out.movedOut)
    }

    @Test
    fun pinningAnAppAlreadyThereChangesNothing() {
        assertEquals(DockEdit.Pinned(dock, null), DockEdit.pin(dock, "a.mail", 4, shown))
    }

    @Test
    fun undoPutsTheAppBackWhereItWas() {
        val removed = DockEdit.remove(dock, "a.mail")
        assertEquals(dock, DockEdit.restore(removed, "a.mail", 2, 4))
    }

    @Test
    fun undoDoesNothingWhenBackAlreadyOrTheDockIsFull() {
        assertEquals(dock, DockEdit.restore(dock, "a.mail", 0, 4))
        val full = listOf("a.phone", "a.web", "a.maps")
        assertEquals(full, DockEdit.restore(full, "a.mail", 1, 3))
    }

    @Test
    fun multiPageDockPinsMovesAcrossPageBoundaryRemovesAndRestores() {
        // 5 apps per screen x 3 swipeable pages = 15 total capacity.
        val capacity = 15
        var list = (1..10).map { "a.p$it" }
        val allShown = (1..16).map { "a.p$it" }.toSet()

        // Pinning up to 15 apps keeps every app without dropping any.
        for (n in 11..15) {
            val res = DockEdit.pin(list, "a.p$n", capacity, allShown)
            assertEquals(null, res.movedOut)
            list = res.dock
        }
        assertEquals(15, list.size)

        // Pinning a 16th app drops the oldest (a.p1).
        val overflow = DockEdit.pin(list, "a.p16", capacity, allShown)
        assertEquals("a.p1", overflow.movedOut)
        assertEquals(15, overflow.dock.size)
        assertEquals("a.p16", overflow.dock.last())

        // Moving the last app of page 0 (index 4: a.p6) right crosses onto page 1 (index 5: a.p7).
        val crossed = DockEdit.move(overflow.dock, "a.p6", 1, allShown)
        assertEquals("a.p7", crossed[4])
        assertEquals("a.p6", crossed[5])

        // Removing and restoring via Undo puts it back at the same slot.
        val removed = DockEdit.remove(crossed, "a.p6")
        assertEquals(14, removed.size)
        assertEquals(crossed, DockEdit.restore(removed, "a.p6", 5, capacity))
    }
}
