package com.victorious.launch.core

import com.victorious.launch.core.backup.BackupConflictPolicy
import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ConfigBackupDiff
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.IconOverride
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupIconEditsTest {
    private val pw = IconOverride("com.pack.icons", "ic_vault", "Vault")
    private val mapsLabel = IconOverride(label = "Maps")
    private val swipeDrawer = GestureBinding(GestureAction.OPEN_DRAWER)
    private val swipeLaunch = GestureBinding(GestureAction.LAUNCH_APP, "com.example.camera")

    private fun import(live: LauncherPreferences, incoming: LauncherPreferences, policy: BackupConflictPolicy) =
        ConfigBackupCodec.import(live, ConfigBackupCodec.exportJson(incoming), dryRun = false, policy = policy, confirmed = true).preferences!!

    @Test
    fun editsRoundTripEvenForAppsWithSecretSoundingNames() {
        val prefs =
            LauncherPreferences(
                iconOverrides = mapOf("com.agilebits.onepassword" to pw, "com.google.maps" to mapsLabel),
                iconSwipes = mapOf("com.agilebits.onepassword" to swipeDrawer, "com.example.mail" to swipeLaunch),
            )
        val back = ConfigBackupCodec.decode(ConfigBackupCodec.exportJson(prefs))
        assertEquals(prefs.iconOverrides, back.iconOverrides)
        assertEquals(prefs.iconSwipes, back.iconSwipes)
    }

    @Test
    fun aFileWithoutEditsOrACallerWithoutThemChangesNothing() {
        val json = ConfigBackupCodec.exportJson(LauncherPreferences(dock = listOf("a.b")))
        assertNull(ConfigBackupCodec.decode(json).iconOverrides)
        val live = LauncherPreferences(iconOverrides = mapOf("a.b" to mapsLabel), iconSwipes = mapOf("a.b" to swipeDrawer))
        val out = ConfigBackupCodec.import(live, json, dryRun = false, policy = BackupConflictPolicy.OVERWRITE, confirmed = true).preferences!!
        assertEquals(live.iconOverrides, out.iconOverrides)
        assertEquals(live.iconSwipes, out.iconSwipes)
        val incoming = LauncherPreferences(iconOverrides = mapOf("a.b" to pw))
        for (p in BackupConflictPolicy.values()) assertNull(import(LauncherPreferences(), incoming, p).iconOverrides)
    }

    @Test
    fun mergeKeepsYourEditsAndFillsTheRest() {
        val live = LauncherPreferences(iconOverrides = mapOf("a.b" to mapsLabel), iconSwipes = emptyMap())
        val incoming = LauncherPreferences(iconOverrides = mapOf("a.b" to pw, "c.d" to pw), iconSwipes = mapOf("c.d" to swipeDrawer))
        val merged = import(live, incoming, BackupConflictPolicy.MERGE_BY_ID)
        assertEquals(mapOf("a.b" to mapsLabel, "c.d" to pw), merged.iconOverrides)
        assertEquals(mapOf("c.d" to swipeDrawer), merged.iconSwipes)
        val skipped = import(live, incoming, BackupConflictPolicy.SKIP)
        assertEquals(live.iconOverrides, skipped.iconOverrides)
        assertEquals(incoming.iconSwipes, skipped.iconSwipes)
    }

    @Test
    fun damagedEntriesAreDropped() {
        val json =
            """{"schemaVersion":1,
              "iconOverrides":[{"package":"bad name","label":"x"},{"package":"a.b"},{"package":"a.c","packPackage":"p.q","drawable":"BAD NAME","label":"  Ok  "}],
              "iconSwipes":[{"package":"a.b","action":"RUN_SOMETHING"},{"package":"a.c","action":"LAUNCH_APP"},{"package":"a.d","action":"OPEN_SEARCH"}]}"""
        val (prefs, notes) = ConfigBackupCodec.decodeWithNotes(json)
        assertEquals(mapOf("a.c" to IconOverride(label = "Ok")), prefs.iconOverrides)
        assertEquals(mapOf("a.d" to GestureBinding(GestureAction.OPEN_SEARCH)), prefs.iconSwipes)
        assertTrue(notes.any { it.startsWith("iconOverrides:") })
        assertTrue(notes.any { it.startsWith("iconSwipes:") })
    }

    @Test
    fun previewListsEditedApps() {
        val lines =
            ConfigBackupDiff.of(
                LauncherPreferences(iconOverrides = mapOf("a.b" to mapsLabel), iconSwipes = emptyMap()),
                LauncherPreferences(iconOverrides = mapOf("a.b" to pw), iconSwipes = mapOf("c.d" to swipeDrawer)),
            )
        assertTrue(lines.single { it.field == "App icon and name edits" }.summary.contains("changed a.b"))
        assertTrue(lines.single { it.field == "Icon swipe actions" }.summary.contains("added c.d"))
    }
}
