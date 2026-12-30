package com.victorious.launch.core

import com.victorious.launch.core.fleet.DroidCommandQuickAction
import com.victorious.launch.core.fleet.DroidCommandWidgetCopy
import com.victorious.launch.core.fleet.DroidCommandWidgetCopy.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DroidCommandWidgetCopyTest {
    @Test
    fun missingApp_comesBeforeAddOnOff() {
        assertEquals(State.NOT_INSTALLED, DroidCommandWidgetCopy.state(installedTrusted = false, addOnOn = false))
        assertEquals(State.NOT_INSTALLED, DroidCommandWidgetCopy.state(installedTrusted = false, addOnOn = true))
        assertEquals(State.ADDON_OFF, DroidCommandWidgetCopy.state(installedTrusted = true, addOnOn = false))
        assertEquals(State.READY, DroidCommandWidgetCopy.state(installedTrusted = true, addOnOn = true))
    }

    @Test
    fun onlyNotReadyCards_haveAFixButton() {
        assertNull(DroidCommandWidgetCopy.fixButton(State.READY))
        assertEquals("Get it", DroidCommandWidgetCopy.fixButton(State.NOT_INSTALLED))
        assertEquals("Turn on", DroidCommandWidgetCopy.fixButton(State.ADDON_OFF))
    }

    @Test
    fun compact_belowOneRowOnly() {
        assertTrue(DroidCommandWidgetCopy.compact(70))
        assertTrue(DroidCommandWidgetCopy.compact(109))
        assertFalse(DroidCommandWidgetCopy.compact(110))
        assertFalse(DroidCommandWidgetCopy.compact(180))
        // No size reported yet: show the full layout.
        assertFalse(DroidCommandWidgetCopy.compact(0))
    }

    @Test
    fun labels_fitAndCoverEveryScreen() {
        assertEquals("Automate", DroidCommandWidgetCopy.buttonLabel(DroidCommandQuickAction.AUTOMATION))
        assertEquals("Chat", DroidCommandWidgetCopy.buttonLabel(DroidCommandQuickAction.CHAT))
        DroidCommandWidgetCopy.FULL_BUTTONS.forEach { assertTrue(DroidCommandWidgetCopy.buttonLabel(it).length <= 8) }
        assertTrue(DroidCommandWidgetCopy.FULL_BUTTONS.containsAll(DroidCommandWidgetCopy.COMPACT_BUTTONS))
        assertFalse(DroidCommandWidgetCopy.FULL_BUTTONS.contains(DroidCommandQuickAction.ASK))
    }
}
