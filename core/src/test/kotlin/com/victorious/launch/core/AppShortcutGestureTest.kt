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

class AppShortcutGestureTest {
    private val compose = GestureBinding(GestureAction.APP_SHORTCUT, GestureMap.shortcutTarget("com.victorious.sms", "compose:new"))

    @Test
    fun offeredForHomeGesturesOnly() {
        assertTrue(GestureAction.APP_SHORTCUT in GestureMap.actionsFor(HomeGesture.SWIPE_UP))
        assertFalse(GestureAction.APP_SHORTCUT in GestureMap.actionsFor(HomeGesture.HEADSET_LONG_PRESS))
        assertFalse(GestureAction.APP_SHORTCUT in IconSwipes.ACTIONS)
    }

    @Test
    fun targetRoundTripsIncludingColonsInTheId() {
        assertEquals("com.victorious.sms" to "compose:new", GestureMap.shortcutOf(compose))
        val enc = GestureMap.encode(mapOf(HomeGesture.DOUBLE_TAP to compose))
        assertEquals("DOUBLE_TAP=APP_SHORTCUT:com.victorious.sms/compose:new", enc)
        assertEquals(compose, GestureMap.decode(enc)[HomeGesture.DOUBLE_TAP])
    }

    @Test
    fun malformedTargetsAreDropped() {
        listOf("", "com.victorious.sms", "com.victorious.sms/", "/id", "not a package/id", "x/id").forEach { t ->
            assertNull(t, GestureMap.decode("DOUBLE_TAP=APP_SHORTCUT:$t")[HomeGesture.DOUBLE_TAP])
        }
        assertNull(GestureMap.shortcutOf(GestureBinding(GestureAction.APP_SHORTCUT, "com.a.b/" + "x".repeat(GestureMap.MAX_SHORTCUT_ID + 1))))
        assertEquals(GestureBinding.NONE, GestureMap.resolve(HomeGesture.DOUBLE_TAP, mapOf(HomeGesture.DOUBLE_TAP to GestureBinding(GestureAction.APP_SHORTCUT, null))))
        assertNull(GestureMap.shortcutOf(GestureBinding(GestureAction.LAUNCH_APP, "com.a.b/x")))
    }

    @Test
    fun backupsKeepTheShortcut() {
        val back = ConfigBackupCodec.decode(ConfigBackupCodec.exportJson(LauncherPreferences(gestures = mapOf(HomeGesture.SWIPE_UP to compose))))
        assertEquals(compose, back.gestures?.get(HomeGesture.SWIPE_UP))
    }
}
