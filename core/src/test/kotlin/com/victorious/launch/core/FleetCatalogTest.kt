package com.victorious.launch.core

import com.victorious.launch.core.fleet.FleetApp
import com.victorious.launch.core.fleet.FleetCatalog
import com.victorious.launch.core.fleet.FleetManifest
import com.victorious.launch.core.fleet.FleetManifestCodec
import com.victorious.launch.core.launcher.AppClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetCatalogTest {
    private fun app(pkg: String, repo: String, name: String = pkg) =
        FleetApp(pkg, name, repo, pkg, "1.0", 1, false, "v1", null, emptyList())

    @Test
    fun bundledSnapshotIsPackagedAndListsThePublicDownloadableApps() {
        val snap = FleetCatalog.bundled()
        assertNotNull("bundled fleet-catalog.json must be on the classpath", snap)
        assertEquals(1, snap!!.schemaVersion)
        assertTrue(snap.generatedAt.isNotBlank())
        // The live fleet-manifest feed on Dec 27, 2026 (generated 19:08 UTC): 15 public apps with an APK.
        assertEquals(
            setOf(
                "ai.droidcommand.app", "ai.rootforge.os.debug", "com.victorious.keyboard.debug", "com.termux",
                "ai.hackerai.companion", "ai.victorious.filemanager.debug", "ai.edlcommander.companion",
                "com.victorious.mesh", "com.victorious.mango", "com.victorious.sms", "com.victorious.launch",
                "com.victorious.spoof", "com.victorious.taskbar", "com.victorious.pyraclaw", "com.victorious.gps",
            ),
            snap.apps.map { it.applicationId }.toSet(),
        )
        snap.apps.forEach { a ->
            assertTrue(a.repo, a.repo.startsWith("Victorious93/"))
            assertTrue(a.name + " has a download", a.assets.isNotEmpty())
            assertFalse(a.name + " is private", FleetCatalog.isPrivate(a.repo, listOf(a.applicationId)))
        }
    }

    @Test
    fun teamVictoriousIsNeverListed() {
        assertTrue(FleetCatalog.isPrivate("Victorious93/TeamVictorious", emptyList()))
        assertTrue(FleetCatalog.isPrivate("teamvictorious", emptyList()))
        assertTrue(FleetCatalog.isPrivate(null, listOf("com.victorious.teamvictorious")))
        assertTrue(FleetCatalog.isPrivate("", listOf("com.victorious.teamvictorious.debug")))
        val feed = FleetManifest(
            1, "x",
            listOf(
                app("com.victorious.teamvictorious", "Victorious93/TeamVictorious", "Team Victorious"),
                app("com.victorious.launch", "Victorious93/victorlaunch"),
            ),
        )
        assertEquals(listOf("com.victorious.launch"), FleetCatalog.publicOnly(feed).apps.map { it.applicationId })
        assertFalse(FleetCatalog.bundled()!!.apps.any { it.applicationId.startsWith("com.victorious.teamvictorious") })
    }

    @Test
    fun privateRepoAppsAreLeftOutOfTheFeed() {
        val feed = FleetManifest(
            1, "x",
            listOf(
                app("ai.victorious.fleetguide", "Victorious93/Fleet-Guide"),
                app("com.victorious.trade", "Victorious93/victortrade"),
                app("com.victorious.mesh", "Victorious93/victorious-mesh"),
            ),
        )
        assertEquals(listOf("com.victorious.mesh"), FleetCatalog.publicOnly(feed).apps.map { it.applicationId })
        assertFalse(FleetCatalog.isPrivate("Victorious93/victorious-mesh", listOf("com.victorious.mesh")))
    }

    @Test
    fun savedFeedWinsAndTheSnapshotFillsInBeforeTheFirstRead() {
        val saved = FleetManifest(1, "saved", listOf(app("com.victorious.mesh", "Victorious93/victorious-mesh")))
        assertEquals("saved", FleetCatalog.effective(saved)!!.generatedAt)
        val before = FleetCatalog.effective(null)
        assertNotNull(before)
        assertEquals(FleetCatalog.bundled()!!.apps, before!!.apps)
        assertNull(FleetCatalog.effective(null, null))
    }

    @Test
    fun snapshotTextParsesWithTheFeedCodec() {
        val text = FleetCatalog.bundledText()
        assertNotNull(text)
        assertEquals(FleetCatalog.bundled()!!.apps.size, FleetManifestCodec.parse(text!!).apps.size)
    }

    @Test
    fun standaloneAppsStayOutOfTheSnapshot() {
        assertTrue(FleetCatalog.bundled()!!.apps.none { it.applicationId in AppClassifier.STANDALONE })
    }
}
