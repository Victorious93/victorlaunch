package com.victorious.launch.core

import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HeadsetPressCounter
import com.victorious.launch.core.launcher.HomeGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeadsetPressCounterTest {
    private fun tap(c: HeadsetPressCounter, at: Long, hold: Long = 80): Long? {
        c.onDown(at)
        return c.onUp(at + hold).deadline
    }

    @Test
    fun singlePressIsIgnored() {
        val c = HeadsetPressCounter()
        val d = tap(c, 0)!!
        assertNull(c.onTimeout(d))
    }

    @Test
    fun doubleAndTriplePress() {
        val c = HeadsetPressCounter()
        tap(c, 0)
        val d = tap(c, 250)!!
        assertNull(c.onTimeout(d - 1))
        assertEquals(HomeGesture.HEADSET_DOUBLE_PRESS, c.onTimeout(d))
        tap(c, 5000)
        tap(c, 5250)
        val d3 = tap(c, 5500)!!
        assertEquals(HomeGesture.HEADSET_TRIPLE_PRESS, c.onTimeout(d3))
    }

    @Test
    fun earlierDeadlineDoesNotCutAPressSequenceShort() {
        val c = HeadsetPressCounter()
        val first = tap(c, 0)!!
        tap(c, 300)
        assertNull(c.onTimeout(first)) // a second press came after the first deadline was set
    }

    @Test
    fun slowPressesDoNotCount() {
        val c = HeadsetPressCounter()
        assertNull(c.onTimeout(tap(c, 0)!!))
        assertNull(c.onTimeout(tap(c, 2000)!!))
    }

    @Test
    fun longPress() {
        val c = HeadsetPressCounter()
        c.onDown(0)
        c.onDown(500) // key repeat
        val r = c.onUp(900)
        assertEquals(HomeGesture.HEADSET_LONG_PRESS, r.gesture)
        assertNull(r.deadline)
    }

    @Test
    fun buttonTriggersAreHeadsetTriggersAndOffByDefault() {
        listOf(HomeGesture.HEADSET_DOUBLE_PRESS, HomeGesture.HEADSET_TRIPLE_PRESS, HomeGesture.HEADSET_LONG_PRESS).forEach {
            assertEquals(true, it in GestureMap.HEADSET_TRIGGERS)
            assertEquals(GestureAction.NOOP, GestureMap.resolve(it, emptyMap()).action)
        }
    }
}
