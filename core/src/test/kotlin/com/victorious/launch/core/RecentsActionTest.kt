package com.victorious.launch.core

import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HomeGesture
import com.victorious.launch.core.launcher.IconSwipes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentsActionTest {
    @Test
    fun recentsIsOfferedButNeverSetByDefault() {
        assertTrue(GestureAction.OPEN_RECENTS in GestureMap.USER_ACTIONS)
        assertTrue(GestureAction.OPEN_RECENTS in GestureMap.TRIGGER_ACTIONS)
        assertTrue(GestureAction.OPEN_RECENTS in IconSwipes.ACTIONS)
        assertFalse(GestureAction.OPEN_RECENTS in GestureMap.DEFAULT.values)
    }

    @Test
    fun recentsRunsFromAnyApp() {
        assertFalse(GestureMap.needsHomeInFront(GestureAction.OPEN_RECENTS))
    }

    @Test
    fun recentsSurvivesEncodeAndDecode() {
        val m = mapOf(HomeGesture.DOUBLE_TAP to GestureBinding(GestureAction.OPEN_RECENTS))
        assertEquals(m, GestureMap.decode(GestureMap.encode(m)))
    }
}
