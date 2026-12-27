package com.victorious.launch.core

import com.victorious.launch.core.fleet.DroidCommandQuickAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DroidCommandQuickActionsTest {
    @Test
    fun opensOnlyDroidCommandsOwnActions() {
        DroidCommandQuickAction.entries.mapNotNull { it.action }.forEach {
            assertTrue(it, it.startsWith("ai.droidcommand.app.action.OPEN_"))
        }
        assertNull(DroidCommandQuickAction.ASK.action)
    }

    @Test
    fun readsButtonNamesAndRejectsOthers() {
        assertEquals(DroidCommandQuickAction.NOTES, DroidCommandQuickAction.fromName("NOTES"))
        assertNull(DroidCommandQuickAction.fromName("ai.droidcommand.app.action.OPEN_NOTES"))
        assertNull(DroidCommandQuickAction.fromName("RUN_SHELL"))
        assertNull(DroidCommandQuickAction.fromName(null))
    }

    @Test
    fun subtitleSaysWhatIsMissing() {
        assertTrue(DroidCommandQuickAction.subtitle(true).contains("asks you"))
        assertTrue(DroidCommandQuickAction.subtitle(false).contains("Install DroidCommand AI"))
    }
}
