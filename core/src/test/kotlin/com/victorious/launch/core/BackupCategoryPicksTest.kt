package com.victorious.launch.core

import com.victorious.launch.core.backup.BackupConflictPolicy
import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ConfigBackupDiff
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.launcher.AppCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCategoryPicksTest {
    private val picks = mapOf("com.example.chat" to AppCategory.AI, "com.example.clock" to AppCategory.TOOLS)

    @Test
    fun picksRoundTripAndOldFilesLeaveThemAlone() {
        val back = ConfigBackupCodec.decode(ConfigBackupCodec.exportJson(LauncherPreferences(categoryOverrides = picks)))
        assertEquals(picks, back.categoryOverrides)
        // A file from before this field: not loaded, so an import keeps the phone's picks.
        assertNull(ConfigBackupCodec.decode(ConfigBackupCodec.exportJson(LauncherPreferences())).categoryOverrides)
        assertFalse(ConfigBackupCodec.exportJson(LauncherPreferences()).contains("categoryOverrides"))
    }

    @Test
    fun badEntriesAreSkippedWithANote() {
        val json =
            """{"schemaVersion":1,"dock":[],"workspace":[],"categoryOverrides":[
              {"package":"com.example.chat","category":"AI"},
              {"package":"com.example.chat","category":"GAMES"},
              {"package":"not an app","category":"AI"},
              {"package":"com.example.x","category":"SPACESHIPS"}]}"""
        val (prefs, notes) = ConfigBackupCodec.decodeWithNotes(json)
        assertEquals(mapOf("com.example.chat" to AppCategory.AI), prefs.categoryOverrides)
        assertTrue(notes.any { it.startsWith("categoryOverrides: skipped 3") })
    }

    @Test
    fun mergeKeepsYoursAndOverwriteTakesTheFile() {
        val live = LauncherPreferences(categoryOverrides = mapOf("com.example.chat" to AppCategory.SOCIAL))
        val file = ConfigBackupCodec.exportJson(LauncherPreferences(categoryOverrides = picks))
        val merged = ConfigBackupCodec.import(live, file, dryRun = true, policy = BackupConflictPolicy.MERGE_BY_ID, confirmed = false).preferences!!
        assertEquals(AppCategory.SOCIAL, merged.categoryOverrides!!["com.example.chat"])
        assertEquals(AppCategory.TOOLS, merged.categoryOverrides!!["com.example.clock"])
        val over = ConfigBackupCodec.import(live, file, dryRun = true, policy = BackupConflictPolicy.OVERWRITE, confirmed = false).preferences!!
        assertEquals(picks, over.categoryOverrides)
        val line = ConfigBackupDiff.of(live, over).first { it.field == "Drawer category picks" }
        assertTrue(line.changed)
    }

    @Test
    fun newCategoriesRoundTripAndOlderPicksStillImport() {
        val newPicks =
            mapOf(
                "com.example.browser" to AppCategory.BROWSERS,
                "com.example.sms" to AppCategory.MESSAGING,
                "com.example.camera" to AppCategory.PHOTOS,
                "com.example.files" to AppCategory.FILES,
            )
        val back = ConfigBackupCodec.decode(ConfigBackupCodec.exportJson(LauncherPreferences(categoryOverrides = newPicks)))
        assertEquals(newPicks, back.categoryOverrides)
        // A backup made before the redesign: every old name still imports.
        val old =
            """{"schemaVersion":1,"dock":[],"workspace":[],"categoryOverrides":[
              {"package":"com.example.a","category":"TOOLS"},
              {"package":"com.example.b","category":"SOCIAL"},
              {"package":"com.example.c","category":"MEDIA"},
              {"package":"com.example.d","category":"FLEET"},
              {"package":"com.example.e","category":"FINANCE"}]}"""
        val (prefs, notes) = ConfigBackupCodec.decodeWithNotes(old)
        assertEquals(
            mapOf(
                "com.example.a" to AppCategory.TOOLS,
                "com.example.b" to AppCategory.SOCIAL,
                "com.example.c" to AppCategory.MEDIA,
                "com.example.d" to AppCategory.FLEET,
                "com.example.e" to AppCategory.FINANCE,
            ),
            prefs.categoryOverrides,
        )
        assertFalse(notes.any { it.startsWith("categoryOverrides: skipped") })
    }
}
