package com.victorious.launch.core

import com.victorious.launch.core.backup.BackupConflictPolicy
import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ConfigBackupDiff
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.launcher.DrawerTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupDrawerTabsTest {
    private val work = DrawerTab("w", "Work", listOf("a.mail", "a.docs"))
    private val games = DrawerTab("g", "Games", listOf("a.chess"))

    private fun import(live: LauncherPreferences, incoming: LauncherPreferences, policy: BackupConflictPolicy) =
        ConfigBackupCodec.import(live, ConfigBackupCodec.exportJson(incoming), dryRun = false, policy = policy, confirmed = true).preferences!!

    @Test
    fun tabsRoundTripWhenIncluded() {
        val back = ConfigBackupCodec.decode(ConfigBackupCodec.exportJson(LauncherPreferences(drawerTabs = listOf(work, games))))
        assertEquals(listOf(work, games), back.drawerTabs)
    }

    @Test
    fun aBackupWithoutTabsLeavesThemUntouched() {
        val json = ConfigBackupCodec.exportJson(LauncherPreferences(dock = listOf("a.b")))
        assertTrue("drawerTabs" !in json)
        assertNull(ConfigBackupCodec.decode(json).drawerTabs)
        val live = LauncherPreferences(drawerTabs = listOf(work))
        val out = ConfigBackupCodec.import(live, json, dryRun = false, policy = BackupConflictPolicy.OVERWRITE, confirmed = true).preferences!!
        assertEquals(listOf(work), out.drawerTabs)
    }

    @Test
    fun policiesTreatTabsLikeTheOtherLists() {
        val incoming = LauncherPreferences(drawerTabs = listOf(games, work.copy(title = "Old work")))
        assertEquals(listOf(work), import(LauncherPreferences(drawerTabs = listOf(work)), incoming, BackupConflictPolicy.SKIP).drawerTabs)
        assertEquals(listOf(games, work.copy(title = "Old work")), import(LauncherPreferences(drawerTabs = emptyList()), incoming, BackupConflictPolicy.SKIP).drawerTabs)
        assertEquals(listOf(work, games), import(LauncherPreferences(drawerTabs = listOf(work)), incoming, BackupConflictPolicy.MERGE_BY_ID).drawerTabs)
        assertEquals(incoming.drawerTabs, import(LauncherPreferences(drawerTabs = listOf(work)), incoming, BackupConflictPolicy.OVERWRITE).drawerTabs)
    }

    @Test
    fun aCallerThatDidNotLoadTabsNeverGetsThemWritten() {
        val incoming = LauncherPreferences(drawerTabs = listOf(games))
        for (p in BackupConflictPolicy.values()) {
            assertNull(import(LauncherPreferences(), incoming, p).drawerTabs)
        }
    }

    @Test
    fun damagedTabsAreCleanedAndCapped() {
        val many = (1..30).joinToString(",") { """{"id":"t$it","title":"  T\n$it  ","packages":["a.$it",""]}""" }
        val json = """{"schemaVersion":1,"drawerTabs":[{"title":"no id"},{"id":"t1","title":"dup"},$many]}"""
        val (prefs, notes) = ConfigBackupCodec.decodeWithNotes(json)
        val tabs = prefs.drawerTabs!!
        assertEquals(ConfigBackupCodec.MAX_DRAWER_TABS, tabs.size)
        assertEquals("dup", tabs.first().title)
        assertEquals("T 2", tabs[1].title)
        assertEquals(listOf("a.2"), tabs[1].packages)
        assertTrue(notes.any { it.startsWith("drawerTabs:") })
    }

    @Test
    fun previewNamesTabChanges() {
        val lines = ConfigBackupDiff.of(LauncherPreferences(drawerTabs = listOf(work)), LauncherPreferences(drawerTabs = listOf(work, games)))
        val tabs = lines.single { it.field == "Drawer tabs" }
        assertTrue(tabs.changed)
        assertTrue(tabs.summary.contains("Games"))
        assertTrue(ConfigBackupDiff.of(LauncherPreferences(), LauncherPreferences()).none { it.field == "Drawer tabs" })
    }
}
