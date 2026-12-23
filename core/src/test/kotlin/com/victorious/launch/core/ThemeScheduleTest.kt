package com.victorious.launch.core

import com.victorious.launch.core.theme.FleetThemeMode
import com.victorious.launch.core.theme.ThemeSchedule
import com.victorious.launch.core.theme.ThemeSchedule.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeScheduleTest {
    private fun at(h: Int, m: Int = 0) = h * 60 + m

    @Test
    fun offKeepsThePickedTheme() {
        val s = ThemeSchedule()
        assertEquals(FleetThemeMode.LIGHT, s.effective(FleetThemeMode.LIGHT, at(23), systemNight = true))
    }

    @Test
    fun followSystemUsesThePhonesDarkTheme() {
        val s = ThemeSchedule(Kind.FOLLOW_SYSTEM, FleetThemeMode.NEON_RING)
        assertEquals(FleetThemeMode.NEON_RING, s.effective(FleetThemeMode.LIGHT, at(12), systemNight = true))
        assertEquals(FleetThemeMode.LIGHT, s.effective(FleetThemeMode.LIGHT, at(23), systemNight = false))
    }

    @Test
    fun timesWrapPastMidnight() {
        val s = ThemeSchedule(Kind.TIMES, startMin = at(22), endMin = at(7))
        assertTrue(s.isNight(at(22), false))
        assertTrue(s.isNight(at(2, 30), false))
        assertFalse(s.isNight(at(7), false))
        assertFalse(s.isNight(at(12), false))
        assertTrue(s.isNight(at(6, 59), true))
    }

    @Test
    fun timesWithinOneDayAndEqualTimes() {
        val s = ThemeSchedule(Kind.TIMES, startMin = at(13), endMin = at(15))
        assertTrue(s.isNight(at(14), false))
        assertFalse(s.isNight(at(15), false))
        assertFalse(ThemeSchedule(Kind.TIMES, startMin = at(9), endMin = at(9)).isNight(at(9), false))
    }

    @Test
    fun decodeIsTolerantAndOnlyDarkThemesAreNightThemes() {
        val s = ThemeSchedule(Kind.TIMES, FleetThemeMode.NEON_FLEET, at(21, 30), at(6, 15))
        assertEquals(s, ThemeSchedule.decode(s.encode()))
        val bad = ThemeSchedule.decode("kind=NOPE;night=LIGHT;start=x;end=-30;extra=1")
        assertEquals(Kind.OFF, bad.kind)
        assertEquals(FleetThemeMode.DARK, bad.nightMode)
        assertEquals(at(22), bad.startMin)
        assertEquals(at(23, 30), bad.endMin)
        assertEquals("06:05", ThemeSchedule.hhmm(at(6, 5)))
    }
}
