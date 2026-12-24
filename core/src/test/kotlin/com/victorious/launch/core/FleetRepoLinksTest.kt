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

    @Test
    fun theSixteenPickedAppsAreListedAndComingSoonWithoutAFeedEntry() {
        val picked = listOf(
            "com.victorious.victorroot", "framework.victorious.networking.v2", "ai.victorious.notes", "com.victorious.store",
            "com.victorious.tether", "com.victorious.victorauth", "com.victorious.rustdeskv", "com.victorious.victordrax",
            "com.victorious.recovery", "ai.victorious.fleetguide", "com.victorious.victorbase", "com.victorious.victorsignal",
            "com.victorious.mindmap", "com.victorious.trade", "com.victorious.charge", "com.victorious.victorbreach",
        )
        // A loaded feed that has no build for them yet: that is what Coming soon means.
        val dash = FleetDashboardFactory.build(FleetManifest(1, "x", emptyList()), emptyMap(), null, null, nowMs = 0L)
        picked.forEach { pkg ->
            val row = dash.rows.firstOrNull { pkg in it.packages }
            assertNotNull("$pkg is not on the fleet page", row)
            assertTrue("$pkg should be Coming soon", row!!.comingSoon)
            assertNotNull(FleetRepoLinks.url(row.repo))
        }
        // Excluded at Victorious's word: BOZ, VictoryPed and MatchVictorious stay off the fleet list.
        assertFalse(dash.rows.any { r -> r.packages.any { it in setOf("com.victorious.victoryped", "com.victorious.match") } })
    }
}

class FleetComingSoonNeedsAFeedTest {
    @org.junit.Test
    fun withoutAFeedNothingIsComingSoon() {
        val dash = com.victorious.launch.core.fleet.FleetDashboardFactory.build(null, emptyMap(), null, null, nowMs = 0L)
        org.junit.Assert.assertTrue(dash.rows.isNotEmpty())
        org.junit.Assert.assertFalse("no feed loaded, so no row may claim Coming soon", dash.rows.any { it.comingSoon })
        org.junit.Assert.assertFalse(dash.hasManifest)
    }

    @org.junit.Test
    fun theLiveFeedShapeGivesDownloadsNotComingSoon() {
        // The 15 apps in fleet-manifest.json on Dec 24, 2026: each one must offer a download.
        val ids = listOf(
            "ai.droidcommand.app", "ai.rootforge.os.debug", "com.victorious.keyboard.debug", "com.termux",
            "ai.hackerai.companion", "ai.victorious.filemanager.debug", "ai.edlcommander.companion",
            "com.victorious.mesh", "com.victorious.mango", "com.victorious.sms", "com.victorious.spoof",
            "com.victorious.taskbar", "com.victorious.pyraclaw", "com.victorious.gps",
        )
        val feed = com.victorious.launch.core.fleet.FleetManifest(
            1, "2026-12-24",
            ids.map { com.victorious.launch.core.fleet.FleetApp(it, it, "Victorious93/x", it, "1.0", 1, false, "v1", null, emptyList()) },
        )
        val dash = com.victorious.launch.core.fleet.FleetDashboardFactory.build(feed, emptyMap(), null, null, nowMs = 0L)
        ids.forEach { id ->
            val row = dash.rows.first { id in it.packages }
            org.junit.Assert.assertFalse("$id is in the feed, so it is not Coming soon", row.comingSoon)
        }
    }
}
