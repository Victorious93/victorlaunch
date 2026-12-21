package com.victorious.launch.core.glance

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the At a Glance strip can know. Every field is optional except the clock. */
data class GlanceInput(
    val nowMs: Long,
    val zone: ZoneId,
    val nextAlarmMs: Long? = null,
    val nextEvent: GlanceEvent? = null,
    val batteryPct: Int? = null,
    val charging: Boolean = false,
    val use24h: Boolean = false,
    val locale: Locale = Locale.getDefault(),
)

data class GlanceEvent(val title: String, val startMs: Long, val allDay: Boolean, val eventId: Long = 0L)

enum class GlanceKind { DATE, ALARM, EVENT, BATTERY }

data class GlanceLine(val kind: GlanceKind, val text: String)

/**
 * Builds the lines of the At a Glance strip, Pixel / Lawnchair style: the date always, then the
 * next alarm and next calendar event when they fall within [WINDOW_MS], then battery when it is
 * charging or low. Pure, so the wording is unit-tested.
 */
object Glance {
    const val WINDOW_MS = 12L * 60 * 60 * 1000
    const val LOW_BATTERY_PCT = 15

    fun lines(input: GlanceInput): List<GlanceLine> {
        val out = mutableListOf(GlanceLine(GlanceKind.DATE, dateText(input)))
        input.nextAlarmMs?.takeIf { it > input.nowMs && it - input.nowMs <= WINDOW_MS }?.let {
            out += GlanceLine(GlanceKind.ALARM, "Alarm ${dayPrefix(input, it)}${time(input, it)}")
        }
        input.nextEvent?.let { e -> eventText(input, e)?.let { out += GlanceLine(GlanceKind.EVENT, it) } }
        batteryText(input)?.let { out += GlanceLine(GlanceKind.BATTERY, it) }
        return out
    }

    fun dateText(input: GlanceInput): String =
        DateTimeFormatter.ofPattern("EEEE, MMMM d", input.locale).format(Instant.ofEpochMilli(input.nowMs).atZone(input.zone))

    private fun eventText(input: GlanceInput, e: GlanceEvent): String? {
        val title = e.title.trim().ifBlank { "Event" }.take(MAX_TITLE)
        if (e.allDay) {
            val today = localDate(input, input.nowMs)
            // All-day events are stored at UTC midnight; read their date in UTC.
            val day = Instant.ofEpochMilli(e.startMs).atZone(ZoneId.of("UTC")).toLocalDate()
            return when (day) {
                today -> "Today: $title"
                today.plusDays(1) -> "Tomorrow: $title"
                else -> null
            }
        }
        val delta = e.startMs - input.nowMs
        if (delta < -NOW_GRACE_MS || delta > WINDOW_MS) return null
        if (delta <= 0) return "Now: $title"
        val mins = (delta + 59_999) / 60_000
        return if (mins <= 60) {
            "$title in $mins min"
        } else {
            "$title ${dayPrefix(input, e.startMs)}at ${time(input, e.startMs)}"
        }
    }

    private fun batteryText(input: GlanceInput): String? {
        val pct = input.batteryPct?.coerceIn(0, 100) ?: return null
        return when {
            input.charging && pct >= 100 -> "Charged"
            input.charging -> "Charging, $pct%"
            pct <= LOW_BATTERY_PCT -> "Battery low, $pct%"
            else -> null
        }
    }

    private fun localDate(input: GlanceInput, ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(input.zone).toLocalDate()

    private fun dayPrefix(input: GlanceInput, ms: Long): String =
        if (localDate(input, ms) == localDate(input, input.nowMs)) "" else "tomorrow "

    private fun time(input: GlanceInput, ms: Long): String {
        val pattern = if (input.use24h) "HH:mm" else "h:mm a"
        return DateTimeFormatter.ofPattern(pattern, input.locale).format(Instant.ofEpochMilli(ms).atZone(input.zone))
    }

    private const val MAX_TITLE = 40
    private const val NOW_GRACE_MS = 10L * 60 * 1000
}
