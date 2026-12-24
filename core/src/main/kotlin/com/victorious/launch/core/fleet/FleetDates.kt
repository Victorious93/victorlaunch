package com.victorious.launch.core.fleet

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Updated Dec 23" under each fleet app, from the release's GitHub publish time. */
object FleetDates {
    private val SAME_YEAR = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val OTHER_YEAR = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    /** Null when the feed gives no time or one that can't be read. Shown in the phone's time zone. */
    fun updatedLabel(publishedAt: String?, zone: ZoneId, now: Instant): String? {
        val at = publishedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val day = at.atZone(zone).toLocalDate()
        val today = now.atZone(zone).toLocalDate()
        val text =
            when {
                day == today -> "today"
                day == today.minusDays(1) -> "yesterday"
                day.year == today.year -> SAME_YEAR.format(day)
                else -> OTHER_YEAR.format(day)
            }
        return "Updated $text"
    }
}
