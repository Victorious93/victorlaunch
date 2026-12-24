package com.victorious.launch.core

import com.victorious.launch.core.launcher.FleetShortcut
import com.victorious.launch.core.launcher.FleetShortcuts
import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HomeGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetShortcutsTest {
    @Test
    fun actionsMapToTheirShortcutsAndAreOfferedButOff() {
        assertEquals(FleetShortcut.TERMINAL, FleetShortcuts.forAction(GestureAction.OPEN_TERMINAL))
        assertEquals(FleetShortcut.TOOLBOX, FleetShortcuts.forAction(GestureAction.OPEN_TOOLBOX))
        assertEquals(FleetShortcut.ASSISTANT, FleetShortcuts.forAction(GestureAction.ASK_DROIDCOMMAND))
        assertTrue(GestureAction.ASK_DROIDCOMMAND in GestureMap.USER_ACTIONS)
        assertNull(FleetShortcuts.forAction(GestureAction.OPEN_DRAWER))
        assertTrue(GestureAction.OPEN_TERMINAL in GestureMap.USER_ACTIONS)
        assertTrue(GestureAction.OPEN_TOOLBOX in GestureMap.USER_ACTIONS)
        assertFalse(GestureAction.OPEN_TERMINAL in GestureMap.DEFAULT.values)
        assertTrue(GestureMap.needsHomeInFront(GestureAction.OPEN_TERMINAL))
    }

    @Test
    fun searchFindsBothByCommonWords() {
        assertEquals(listOf(FleetShortcut.TERMINAL), FleetShortcuts.search("term"))
        assertEquals(listOf(FleetShortcut.TERMINAL), FleetShortcuts.search("command line"))
        assertEquals(listOf(FleetShortcut.TOOLBOX), FleetShortcuts.search("Tool"))
        assertEquals(listOf(FleetShortcut.TERMINAL, FleetShortcut.TOOLBOX), FleetShortcuts.search("adb"))
        assertEquals(listOf(FleetShortcut.ASSISTANT), FleetShortcuts.search("assistant"))
        assertEquals(listOf(FleetShortcut.NOTES), FleetShortcuts.search("notes"))
        assertTrue(FleetShortcuts.search("t").isEmpty())
        assertTrue(FleetShortcuts.search("maps").isEmpty())
        assertTrue(FleetShortcuts.search("> shell").isEmpty())
    }

    @Test
    fun onlyPublicIntentsArePointedAt() {
        assertNull(FleetShortcut.TERMINAL.intentAction)
        assertEquals("ai.droidcommand.app.action.OPEN_TOOLBOX", FleetShortcut.TOOLBOX.intentAction)
        assertEquals("ai.droidcommand.app.action.OPEN_CHAT", FleetShortcut.ASSISTANT.intentAction)
        assertEquals("ai.droidcommand.app.action.OPEN_NOTES", FleetShortcut.NOTES.intentAction)
    }

    @Test
    fun bindingsSurviveEncodeAndDecode() {
        val m = mapOf(HomeGesture.TWO_FINGER_SWIPE_UP to GestureBinding(GestureAction.OPEN_TERMINAL))
        assertEquals(m, GestureMap.decode(GestureMap.encode(m)))
    }
}
