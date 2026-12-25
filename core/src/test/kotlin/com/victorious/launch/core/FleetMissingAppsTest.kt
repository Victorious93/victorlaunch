package com.victorious.launch.core

import com.victorious.launch.core.fleet.FleetApp
import com.victorious.launch.core.fleet.FleetDashboardFactory
import com.victorious.launch.core.fleet.FleetManifest
import com.victorious.launch.core.fleet.FleetOutsideFeed
import com.victorious.launch.core.fleet.KnownFleetApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dec 25, 2026: "Where is Victor flash or Victorious Flash?" and "there no VictorBots". */
class FleetMissingAppsTest {
    private fun app(id: String, pkg: String) =
        FleetApp(id, id, "Victorious93/$id", pkg, "1.0", 1, false, "v1", null, emptyList())

    private val feed = FleetManifest(1, "2026-12-25T00:00:00Z", listOf(app("victorlaunch", "com.victorious.launch")))

    @Test
    fun victorBotsBrowserAndFlashAreKnownFleetApps() {
        val names = KnownFleetApps.ALL.associate { it.name to it.packages }
        assertEquals(listOf("com.victorious.bots"), names["VictorBots"])
        assertEquals(listOf("com.victorious.browser"), names["Victorious Browser"])
        assertEquals(listOf("com.victorious.flash.android"), names["Victorious Flash"])
        assertTrue("Pyra Claw" in names)
        assertTrue("VictorGPS" in names)
    }

    @Test
    fun theFleetPageShowsThemAsComingSoonWithoutABuild() {
        val rows = FleetDashboardFactory.build(feed, emptyMap(), null, null, nowMs = 0L).rows
        for (name in listOf("VictorBots", "Victorious Browser", "Victorious Flash")) {
            val row = rows.firstOrNull { it.name == name }
            assertTrue("$name missing from the Fleet page", row != null)
            assertTrue("$name should be Coming soon", row!!.comingSoon)
        }
    }

    @Test
    fun installUpdateListsAppsWithNoBuildYet() {
        val coming = FleetOutsideFeed.noBuildYet(feed, emptyMap()).map { it.name }
        assertTrue("VictorBots" in coming)
        assertTrue("Victorious Browser" in coming)
        assertTrue("Victorious Flash" in coming)
        assertFalse("VictorLaunch has a build in the feed", "VictorLaunch" in coming)
        assertEquals(coming.sortedBy { it.lowercase() }, coming)
    }

    @Test
    fun installedOrStandaloneAppsAreNotListedAsComing() {
        val installed = mapOf("com.victorious.bots" to (2 to "0.2.0"))
        val coming = FleetOutsideFeed.noBuildYet(feed, installed).map { it.name }
        assertFalse("VictorBots" in coming)
        assertFalse(coming.any { it.contains("Akbar", ignoreCase = true) || it.contains("Match", ignoreCase = true) })
    }
}
