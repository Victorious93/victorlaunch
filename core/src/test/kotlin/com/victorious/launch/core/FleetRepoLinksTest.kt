package com.victorious.launch.core

import com.victorious.launch.core.fleet.DashboardInstall
import com.victorious.launch.core.fleet.FleetApp
import com.victorious.launch.core.fleet.FleetDashboardFactory
import com.victorious.launch.core.fleet.FleetManifest
import com.victorious.launch.core.fleet.FleetRepoLinks
import com.victorious.launch.core.fleet.KnownFleetApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetRepoLinksTest {
    @Test
    fun linksOnlyToTheFleetOwnersRepos() {
        assertEquals("https://github.com/Victorious93/victorsms", FleetRepoLinks.url("Victorious93/victorsms"))
        assertEquals("https://github.com/Victorious93/victorsms", FleetRepoLinks.url("victorious93/victorsms"))
        assertEquals("https://github.com/Victorious93/VictorBots", FleetRepoLinks.url("VictorBots"))
        assertNull(FleetRepoLinks.url("someone/victorsms"))
        assertNull(FleetRepoLinks.url("Victorious93/../evil"))
        assertNull(FleetRepoLinks.url("Victorious93/a/b"))
        assertNull(FleetRepoLinks.url("Victorious93/name?x=1"))
        assertNull(FleetRepoLinks.url(""))
        assertNull(FleetRepoLinks.url(null))
    }

    @Test
    fun everyKnownFleetAppHasAGitHubLink() {
        KnownFleetApps.ALL.forEach { assertNotNull("${it.name} has no repo link", FleetRepoLinks.url(it.repo)) }
    }

    @Test
    fun standaloneAppsAreNotKnownFleetApps() {
        assertFalse(KnownFleetApps.ALL.any { "com.victorious.victoryped" in it.packages })
        val dash = FleetDashboardFactory.build(null, emptyMap(), null, null, nowMs = 0L)
        assertFalse(dash.rows.any { "com.victorious.victoryped" in it.packages })
    }

    @Test
    fun rowsCarryTheRepoAndComingSoonMeansNothingToDownload() {
        val feed = FleetManifest(1, "x", listOf(FleetApp("sms", "VictorSMS", "Victorious93/victorsms", "com.victorious.sms", "0.4.0", 4, false, "v0.4.0", null, emptyList())))
        val dash = FleetDashboardFactory.build(feed, emptyMap(), null, null, nowMs = 0L)
        val sms = dash.rows.first { "com.victorious.sms" in it.packages }
        assertEquals("Victorious93/victorsms", sms.repo)
        assertFalse(sms.comingSoon)
        val bots = dash.rows.first { "com.victorious.bots" in it.packages }
        assertEquals(DashboardInstall.NOT_INSTALLED, bots.install)
        assertTrue(bots.comingSoon)
        val botsInstalled = FleetDashboardFactory.build(feed, mapOf("com.victorious.bots" to (2 to "0.2.0")), null, null, nowMs = 0L)
            .rows.first { "com.victorious.bots" in it.packages }
        assertFalse(botsInstalled.comingSoon)
    }
}
