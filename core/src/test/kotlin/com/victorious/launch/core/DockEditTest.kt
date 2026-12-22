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
}
