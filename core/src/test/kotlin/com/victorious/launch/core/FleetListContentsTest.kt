package com.victorious.launch.core

import com.victorious.launch.core.fleet.DashboardInstall
import com.victorious.launch.core.fleet.FleetApp
import com.victorious.launch.core.fleet.FleetDashboardFactory
import com.victorious.launch.core.fleet.FleetManifest
import com.victorious.launch.core.fleet.FleetOutsideFeed
import com.victorious.launch.core.fleet.FleetPlanner
import com.victorious.launch.core.fleet.KnownFleetApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetListContentsTest {
    private fun app(pkg: String, name: String) = FleetApp(pkg, name, "r", pkg, "1.0", 1, false, "v1", null, emptyList())

    // An older cached feed that still listed MatchVictorious (removed from the feed in fleet-manifest#24).
    private val oldFeed = FleetManifest(1, "2026-12-20", listOf(app("com.victorious.match", "MatchVictorious"), app("com.victorious.launch", "VictorLaunch")))

    @Test
    fun standaloneAppsNeverBecomeFleetRows() {
        val plan = FleetPlanner.plan(oldFeed, mapOf("com.victorious.match" to (1 to "1.0")))
        assertEquals(listOf("com.victorious.launch"), plan.map { it.app.applicationId })
        val dash = FleetDashboardFactory.build(oldFeed, mapOf("com.victorious.match" to (1 to "1.0")), null, null, nowMs = 0L)
        assertFalse(dash.rows.any { "com.victorious.match" in it.packages })
    }

    @Test
    fun victorBotsAndTheBrowserAreKnownFleetApps() {
        assertTrue(KnownFleetApps.ALL.any { "com.victorious.bots" in it.packages })
        // ShizukuV (Victorious93/ShizukuV, applicationId com.victorious.shizukuv) has no feed release yet.
        assertTrue(KnownFleetApps.ALL.any { "com.victorious.shizukuv" in it.packages })
        val dash = FleetDashboardFactory.build(null, mapOf("com.victorious.bots" to (2 to "0.2.0")), null, null, nowMs = 0L)
        val bots = dash.rows.first { "com.victorious.bots" in it.packages }
        assertEquals("VictorBots", bots.name)
        assertEquals(DashboardInstall.INSTALLED, bots.install)
    }

    @Test
    fun installedFleetAppsOutsideTheFeedAreListed() {
        val installed = mapOf(
            "com.victorious.browser" to (3 to "0.3.0"),
            "com.victorious.bots" to (2 to "0.2.0"),
            "com.victorious.launch" to (1 to "0.1.0"),
        )
        val feed = FleetManifest(1, "x", listOf(app("com.victorious.launch", "VictorLaunch")))
        val outside = FleetOutsideFeed.installed(feed, installed)
        assertEquals(setOf("Victorious Browser", "VictorBots"), outside.map { it.first.name }.toSet())
        assertEquals("0.2.0", outside.first { it.first.name == "VictorBots" }.second)
    }
}
