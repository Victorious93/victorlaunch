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
}
