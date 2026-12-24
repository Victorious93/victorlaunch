package com.victorious.launch.core

import com.victorious.launch.core.battery.BatteryAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAlertTest {
    private fun d(level: Int?, armed: Boolean = true, charging: Boolean = false, pct: Int = 5, enabled: Boolean = true) =
        BatteryAlert.decide(enabled, pct, armed, level, charging)

    @Test
    fun levelsAreTwoToFourteen() {
        assertEquals((2..14).toList(), BatteryAlert.LEVELS)
        assertEquals(2, BatteryAlert.clamp(0))
        assertEquals(14, BatteryAlert.clamp(15))
        assertEquals(9, BatteryAlert.clamp(9))
        assertTrue(BatteryAlert.DEFAULT_PCT in BatteryAlert.LEVELS)
    }

    @Test
    fun percentFromLevelAndScale() {
        assertEquals(5, BatteryAlert.percent(5, 100))
        assertEquals(50, BatteryAlert.percent(128, 255))
        assertNull(BatteryAlert.percent(-1, 100))
        assertNull(BatteryAlert.percent(10, 0))
    }

    @Test
    fun firesOnceAtOrBelowLevel() {
        assertFalse(d(6).notify)
        val first = d(5)
        assertTrue(first.notify)
        assertFalse(first.armed)
        val again = d(4, armed = first.armed)
        assertFalse(again.notify)
        assertFalse(again.armed)
    }

    @Test
    fun wobbleDoesNotFireTwice() {
        // 5% fires, a one-point rise to 6% and a drop back to 5% must stay quiet.
        val up = d(6, armed = false)
        assertFalse(up.armed)
        assertFalse(d(5, armed = up.armed).notify)
    }

    @Test
    fun chargingRearmsAndClears() {
        val plugged = d(4, armed = false, charging = true)
        assertFalse(plugged.notify)
        assertTrue(plugged.armed)
        assertTrue(plugged.clear)
        assertTrue(d(5, armed = plugged.armed).notify)
    }

    @Test
    fun climbingAboveMarginRearms() {
        assertTrue(d(8, armed = false).armed)
        assertFalse(d(7, armed = false).armed)
    }

    @Test
    fun offNeverFires() {
        val off = d(3, enabled = false)
        assertFalse(off.notify)
        assertTrue(off.clear)
    }

    @Test
    fun unknownLevelKeepsState() {
        val unknown = d(null, armed = false)
        assertFalse(unknown.notify)
        assertFalse(unknown.armed)
    }

    @Test
    fun usesPickedLevel() {
        assertFalse(d(3, pct = 2).notify)
        assertTrue(d(2, pct = 2).notify)
        assertTrue(d(14, pct = 14).notify)
        assertEquals("Battery at 4%", BatteryAlert.title(4))
    }
}
