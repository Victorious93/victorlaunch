package com.victorious.launch.core

import com.victorious.launch.core.fleet.FleetDashboardFactory
import com.victorious.launch.core.fleet.KnownFleetApps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Names match each app's own android:label in its Victorious93 repo (checked Dec 24, 2026). */
class FleetNamesTest {
    private fun name(pkg: String) = KnownFleetApps.ALL.first { pkg in it.packages }.name

    @Test
    fun namesAreTheAppsOwnLabels() {
        assertEquals("VictorSuite", name("com.termux"))
        assertEquals("VictorSpoof", name("com.victorious.spoof"))
        assertEquals("Victorious Mesh", name("com.victorious.mesh"))
        assertEquals("VictorMango", name("com.victorious.mango"))
        assertEquals("VictorFiles", name("ai.victorious.filemanager"))
        assertEquals("VictorCam", name("com.victorious.cam"))
        assertEquals("VictorTaskbar", name("com.victorious.taskbar"))
        assertEquals("RootForge OS", name("ai.rootforge.os"))
        assertEquals("Victorious Keyboard", name("com.victorious.keyboard"))
        assertEquals("HackerAI Companion", name("ai.hackerai.companion"))
        assertEquals("Pentest Swarm", name("ai.pentestswarm.companion"))
        assertEquals("VictorRecovery", name("com.victorious.recovery"))
        assertEquals("Victorious Tether", name("com.victorious.tether"))
    }

    @Test
    fun noBareGenericNames() {
        val generic = setOf("Termux", "Spoof", "Mesh", "Mango", "Keyboard", "Taskbar", "File Manager", "RootForge")
        assertFalse(KnownFleetApps.ALL.any { it.name in generic })
    }

    @Test
    fun installedLabelWins() {
        val dash =
            FleetDashboardFactory.build(
                manifest = null,
                installed = mapOf("com.termux" to (1 to "1.0")),
                running = null,
                tray = null,
                nowMs = 0,
                labels = mapOf("com.termux" to "VictorSuite Dev"),
            )
        assertEquals("VictorSuite Dev", dash.rows.first { "com.termux" in it.packages }.name)
        assertEquals("VictorSpoof", dash.rows.first { "com.victorious.spoof" in it.packages }.name)
    }
}
