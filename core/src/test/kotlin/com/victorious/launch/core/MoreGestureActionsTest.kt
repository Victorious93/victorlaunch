package com.victorious.launch.core

import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HomeGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreGestureActionsTest {
    private val added = listOf(GestureAction.GO_TO_MAIN_PAGE, GestureAction.EXPAND_QUICK_SETTINGS, GestureAction.TOGGLE_DOCK)

    @Test
    fun offeredOnHomeButNeverByDefault() {
        added.forEach { assertTrue(it in GestureMap.USER_ACTIONS) }
        added.forEach { assertFalse(it in GestureMap.DEFAULT.values) }
    }

    @Test
    fun onlyQuickSettingsWorksFromAnotherApp() {
        assertTrue(GestureAction.EXPAND_QUICK_SETTINGS in GestureMap.TRIGGER_ACTIONS)
        assertFalse(GestureAction.GO_TO_MAIN_PAGE in GestureMap.TRIGGER_ACTIONS)
        assertFalse(GestureAction.TOGGLE_DOCK in GestureMap.TRIGGER_ACTIONS)
        assertFalse(GestureMap.needsHomeInFront(GestureAction.EXPAND_QUICK_SETTINGS))
        assertTrue(GestureMap.needsHomeInFront(GestureAction.TOGGLE_DOCK))
    }

    @Test
    fun surviveEncodeAndDecode() {
        val m = mapOf(
            HomeGesture.PINCH_OUT to GestureBinding(GestureAction.TOGGLE_DOCK),
            HomeGesture.TWO_FINGER_SWIPE_DOWN to GestureBinding(GestureAction.EXPAND_QUICK_SETTINGS),
            HomeGesture.HOME_BUTTON to GestureBinding(GestureAction.GO_TO_MAIN_PAGE),
        )
        assertEquals(m, GestureMap.decode(GestureMap.encode(m)))
    }
}
