package com.victorious.launch.core

import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.IconSwipes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IconSwipesTest {
    @Test
    fun roundTrip() {
        val m =
            mapOf(
                "com.whatsapp" to GestureBinding(GestureAction.LAUNCH_APP, "org.thoughtcrime.securesms"),
                "com.android.chrome" to GestureBinding(GestureAction.OPEN_SEARCH),
            )
        val text = IconSwipes.encode(m)
        assertEquals("com.android.chrome=OPEN_SEARCH\ncom.whatsapp=LAUNCH_APP:org.thoughtcrime.securesms", text)
        assertEquals(m, IconSwipes.decode(text))
    }

    @Test
    fun decodeSkipsBadLines() {
        val raw = "a.b=LAUNCH_APP\nc.d=NOPE\n=OPEN_DRAWER\ne f=OPEN_DRAWER\ng.h=NEXT_PAGE\ni.j=LOCK_SCREEN\nk.l=NOOP"
        assertEquals(mapOf("i.j" to GestureBinding(GestureAction.LOCK_SCREEN)), IconSwipes.decode(raw))
        assertTrue(IconSwipes.decode(null).isEmpty())
    }

    @Test
    fun setAndClear() {
        val one = IconSwipes.set(emptyMap(), "a.b", GestureBinding(GestureAction.EXPAND_NOTIFICATIONS))
        assertEquals(1, one.size)
        assertTrue(IconSwipes.set(one, "a.b", GestureBinding.NONE).isEmpty())
        assertTrue(IconSwipes.set(one, "a.b", GestureBinding(GestureAction.LAUNCH_APP)).isEmpty())
    }

    @Test
    fun swipeUpClassifier() {
        assertTrue(IconSwipes.isSwipeUp(dx = 5f, dy = -60f, threshold = 40f))
        assertFalse(IconSwipes.isSwipeUp(dx = 5f, dy = -30f, threshold = 40f))
        assertFalse(IconSwipes.isSwipeUp(dx = 0f, dy = 60f, threshold = 40f))
        assertFalse(IconSwipes.isSwipeUp(dx = 60f, dy = -55f, threshold = 40f))
    }
}
