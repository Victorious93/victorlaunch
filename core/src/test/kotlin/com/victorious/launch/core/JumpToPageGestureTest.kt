package com.victorious.launch.core

import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HomeGesture
import com.victorious.launch.core.launcher.IconSwipes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JumpToPageGestureTest {
    private val jump3 = GestureBinding(GestureAction.JUMP_TO_PAGE, "3")

    @Test
    fun offeredForHomeGesturesOnly() {
        assertTrue(GestureAction.JUMP_TO_PAGE in GestureMap.actionsFor(HomeGesture.DOUBLE_TAP))
        assertFalse(GestureAction.JUMP_TO_PAGE in GestureMap.actionsFor(HomeGesture.HEADSET_CONNECTED))
        assertFalse(GestureAction.JUMP_TO_PAGE in IconSwipes.ACTIONS)
    }

    @Test
    fun pageIsStoredAndBadPagesFallToNone() {
        val enc = GestureMap.encode(mapOf(HomeGesture.DOUBLE_TAP to jump3))
        assertEquals("DOUBLE_TAP=JUMP_TO_PAGE:3", enc)
        assertEquals(jump3, GestureMap.decode(enc)[HomeGesture.DOUBLE_TAP])
        assertEquals(3, GestureMap.pageOf(jump3))
        assertNull(GestureMap.decode("DOUBLE_TAP=JUMP_TO_PAGE")[HomeGesture.DOUBLE_TAP])
        assertNull(GestureMap.decode("DOUBLE_TAP=JUMP_TO_PAGE:99")[HomeGesture.DOUBLE_TAP])
        assertNull(GestureMap.decode("DOUBLE_TAP=JUMP_TO_PAGE:com.evil")[HomeGesture.DOUBLE_TAP])
        assertEquals(GestureBinding.NONE, GestureMap.resolve(HomeGesture.DOUBLE_TAP, mapOf(HomeGesture.DOUBLE_TAP to GestureBinding(GestureAction.JUMP_TO_PAGE, "x"))))
        // Other actions still drop a stray target.
        assertEquals(GestureBinding(GestureAction.OPEN_DRAWER), GestureMap.decode("DOUBLE_TAP=OPEN_DRAWER:5")[HomeGesture.DOUBLE_TAP])
        assertEquals(0, GestureMap.pageOf(GestureMap.decode("PINCH_OUT=JUMP_TO_PAGE:0")[HomeGesture.PINCH_OUT]!!))
    }

    @Test
    fun backupsKeepThePage() {
        val prefs = LauncherPreferences(gestures = mapOf(HomeGesture.DOUBLE_TAP to jump3))
        val back = ConfigBackupCodec.decode(ConfigBackupCodec.exportJson(prefs))
        assertEquals(jump3, back.gestures?.get(HomeGesture.DOUBLE_TAP))
    }
}
