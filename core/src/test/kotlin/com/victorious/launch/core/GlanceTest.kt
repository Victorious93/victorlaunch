package com.victorious.launch.core

import com.victorious.launch.core.glance.Glance
import com.victorious.launch.core.glance.GlanceEvent
import com.victorious.launch.core.glance.GlanceInput
import com.victorious.launch.core.glance.GlanceKind
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class GlanceTest {
    private val zone = ZoneId.of("America/New_York")
    private fun at(h: Int, m: Int, day: Int = 21) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private fun input(nowMs: Long = at(9, 0)) = GlanceInput(nowMs = nowMs, zone = zone, locale = Locale.US)
    private fun texts(i: GlanceInput) = Glance.lines(i).map { it.text }

    @Test
    fun dateAlways() {
        assertEquals(listOf("Monday, December 21"), texts(input()))
    }

    @Test
    fun alarmWithinWindow() {
        assertEquals("Alarm 6:30 PM", texts(input().copy(nextAlarmMs = at(18, 30)))[1])
        assertEquals("Alarm tomorrow 7:00 AM", texts(input(at(22, 0)).copy(nextAlarmMs = at(7, 0, day = 22)))[1])
        assertEquals("Alarm 18:30", texts(input().copy(nextAlarmMs = at(18, 30), use24h = true))[1])
        assertEquals(1, texts(input().copy(nextAlarmMs = at(7, 0, day = 23))).size)
        assertEquals(1, texts(input().copy(nextAlarmMs = at(8, 0))).size)
    }

    @Test
    fun events() {
        val soon = GlanceEvent("Standup", at(9, 20), allDay = false)
        assertEquals("Standup in 20 min", texts(input().copy(nextEvent = soon))[1])
        val later = GlanceEvent("Dentist", at(15, 45), allDay = false)
        assertEquals("Dentist at 3:45 PM", texts(input().copy(nextEvent = later))[1])
        val now = GlanceEvent("Call", at(8, 55), allDay = false)
        assertEquals("Now: Call", texts(input().copy(nextEvent = now))[1])
        val old = GlanceEvent("Old", at(7, 0), allDay = false)
        assertEquals(1, texts(input().copy(nextEvent = old)).size)
        val utcMidnight = ZonedDateTime.of(2026, 12, 21, 0, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        assertEquals("Today: Holiday", texts(input().copy(nextEvent = GlanceEvent("Holiday", utcMidnight, allDay = true)))[1])
        val blank = GlanceEvent("  ", at(9, 30), allDay = false)
        assertEquals("Event in 30 min", texts(input().copy(nextEvent = blank))[1])
    }

    @Test
    fun battery() {
        assertEquals("Charging, 64%", texts(input().copy(batteryPct = 64, charging = true))[1])
        assertEquals("Charged", texts(input().copy(batteryPct = 100, charging = true))[1])
        assertEquals("Battery low, 9%", texts(input().copy(batteryPct = 9))[1])
        assertEquals(1, texts(input().copy(batteryPct = 50)).size)
    }

    @Test
    fun order() {
        val i =
            input().copy(
                nextAlarmMs = at(18, 0),
                nextEvent = GlanceEvent("Standup", at(9, 20), allDay = false),
                batteryPct = 10,
            )
        assertEquals(
            listOf(GlanceKind.DATE, GlanceKind.ALARM, GlanceKind.EVENT, GlanceKind.BATTERY),
            Glance.lines(i).map { it.kind },
        )
    }
}
