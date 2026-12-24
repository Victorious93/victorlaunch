package com.victorious.launch.core

import com.victorious.launch.core.fleet.FleetDates
import com.victorious.launch.core.fleet.FleetManifestCodec
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FleetDatesTest {
    private val ny = ZoneId.of("America/New_York")
    private val now = Instant.parse("2026-12-24T18:00:00Z")

    @Test
    fun labels() {
        assertEquals("Updated today", FleetDates.updatedLabel("2026-12-24T15:00:00Z", ny, now))
        assertEquals("Updated yesterday", FleetDates.updatedLabel("2026-12-23T15:00:00Z", ny, now))
        assertEquals("Updated Dec 14", FleetDates.updatedLabel("2026-12-14T06:02:47Z", ny, now))
        assertEquals("Updated Nov 19, 2025", FleetDates.updatedLabel("2025-11-19T18:34:24Z", ny, now))
    }

    @Test
    fun usesThePhonesTimeZone() {
        // 03:00 UTC on Dec 14 is still Dec 13 in New York.
        assertEquals("Updated Dec 13", FleetDates.updatedLabel("2026-12-14T03:00:00Z", ny, now))
    }

    @Test
    fun missingOrBadTimesShowNothing() {
        assertNull(FleetDates.updatedLabel(null, ny, now))
        assertNull(FleetDates.updatedLabel("not a date", ny, now))
    }

    @Test
    fun theFeedsPublishedAtIsRead() {
        val m = FleetManifestCodec.parse("""{"schemaVersion":1,"generatedAt":"x","apps":[{"applicationId":"com.victorious.sms","publishedAt":"2026-12-14T06:02:47Z"},{"applicationId":"com.victorious.mesh"}]}""")
        assertEquals("2026-12-14T06:02:47Z", m.apps[0].publishedAt)
        assertNull(m.apps[1].publishedAt)
    }
}
