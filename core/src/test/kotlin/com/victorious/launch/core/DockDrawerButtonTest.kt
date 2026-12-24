package com.victorious.launch.core

import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HomeGesture
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockDrawerButtonTest {
    @Test
    fun hiddenWhenAppsArePinnedAndSwipeUpOpensTheDrawer() {
        assertFalse(GestureMap.showDockDrawerButton(3, emptyMap()))
    }

    @Test
    fun shownWhenTheDockIsEmpty() {
        assertTrue(GestureMap.showDockDrawerButton(0, emptyMap()))
    }

    @Test
    fun shownWhenNoGestureOpensTheDrawer() {
        val none = HomeGesture.entries.associateWith { GestureBinding(GestureAction.NOOP) }
        assertFalse(GestureMap.drawerReachable(none))
        assertTrue(GestureMap.showDockDrawerButton(4, none))
    }
}
