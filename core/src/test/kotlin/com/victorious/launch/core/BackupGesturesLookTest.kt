package com.victorious.launch.core

import com.victorious.launch.core.backup.BackupConflictPolicy
import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ConfigBackupDiff
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.HomeGesture
import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.core.launcher.IconShape
import com.victorious.launch.core.search.CustomShortcut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupGesturesLookTest {
    private val gestures =
        mapOf(
            HomeGesture.DOUBLE_TAP to GestureBinding(GestureAction.LOCK_SCREEN),
            HomeGesture.SWIPE_DOWN to GestureBinding(GestureAction.LAUNCH_APP, "com.example.cam"),
            HomeGesture.HEADSET_CONNECTED to GestureBinding(GestureAction.LAUNCH_APP, "com.example.music"),
        )
    private val wiki = CustomShortcut("wiki", "https://en.wikipedia.org/wiki/%s")
    private val look = HomeLayoutConfig(dockIcons = 6, iconShape = IconShape.entries.last(), showLabels = false)

    private fun import(live: LauncherPreferences, incoming: LauncherPreferences, policy: BackupConflictPolicy) =
        ConfigBackupCodec.import(live, ConfigBackupCodec.exportJson(incoming), dryRun = false, policy = policy, confirmed = true).preferences!!

    @Test
    fun gesturesShortcutsAndLookRoundTrip() {
        val prefs = LauncherPreferences(gestures = gestures, customShortcuts = listOf(wiki), homeLook = look)
        val back = ConfigBackupCodec.decode(ConfigBackupCodec.exportJson(prefs))
        assertEquals(gestures, back.gestures)
        assertEquals(listOf(wiki), back.customShortcuts)
        assertEquals(look, back.homeLook)
    }

    @Test
    fun absentOrNotLoadedLeavesThemAlone() {
        val json = ConfigBackupCodec.exportJson(LauncherPreferences(dock = listOf("a.b")))
        val back = ConfigBackupCodec.decode(json)
        assertNull(back.gestures)
        assertNull(back.homeLook)
        val live = LauncherPreferences(gestures = gestures, customShortcuts = listOf(wiki), homeLook = look)
        val out = ConfigBackupCodec.import(live, json, dryRun = false, policy = BackupConflictPolicy.OVERWRITE, confirmed = true).preferences!!
        assertEquals(gestures, out.gestures)
        assertEquals(listOf(wiki), out.customShortcuts)
        assertEquals(look, out.homeLook)
        val incoming = LauncherPreferences(gestures = gestures, homeLook = look)
        for (p in BackupConflictPolicy.values()) {
            assertNull(import(LauncherPreferences(), incoming, p).gestures)
            assertNull(import(LauncherPreferences(), incoming, p).homeLook)
        }
    }

    @Test
    fun mergeKeepsYoursAndAFileNeverChangesTheLayoutLock() {
        val mine = CustomShortcut("WIKI", "https://example.org/%s")
        val live =
            LauncherPreferences(
                gestures = mapOf(HomeGesture.DOUBLE_TAP to GestureBinding(GestureAction.OPEN_SEARCH)),
                customShortcuts = listOf(mine),
                homeLook = HomeLayoutConfig(layoutLocked = true),
            )
        val incoming =
            LauncherPreferences(
                gestures = gestures,
                customShortcuts = listOf(wiki, CustomShortcut("maps", "geo:0,0?q=%s")),
                homeLook = look,
            )
        val merged = import(live, incoming, BackupConflictPolicy.MERGE_BY_ID)
        assertEquals(GestureBinding(GestureAction.OPEN_SEARCH), merged.gestures!![HomeGesture.DOUBLE_TAP])
        assertEquals(3, merged.gestures!!.size)
        assertEquals(listOf("WIKI", "maps"), merged.customShortcuts!!.map { it.name })
        assertEquals(live.homeLook, merged.homeLook)
        val overwritten = import(live, incoming, BackupConflictPolicy.OVERWRITE)
        assertEquals(6, overwritten.homeLook!!.dockIcons)
        assertTrue(overwritten.homeLook!!.layoutLocked)
        val unlockedLive = live.copy(homeLook = HomeLayoutConfig())
        val lockedFile = incoming.copy(homeLook = look.copy(layoutLocked = true))
        assertFalse(import(unlockedLive, lockedFile, BackupConflictPolicy.OVERWRITE).homeLook!!.layoutLocked)
    }

    @Test
    fun damagedEntriesAreDroppedAndValuesClamped() {
        val json =
            """{"schemaVersion":1,
              "gestures":[{"gesture":"SWIPE_LEFT","action":"OPEN_DRAWER"},{"gesture":"DOUBLE_TAP","action":"NEXT_PAGE"},
                {"gesture":"PINCH_OUT","action":"LAUNCH_APP"},{"gesture":"PINCH_IN","action":"OPEN_SEARCH"}],
              "customShortcuts":[{"name":"x","link":"javascript:alert(1)"},{"name":"ok","link":"https://a.example/%s"},{"name":"OK","link":"https://b.example"}],
              "homeLook":{"dockIcons":"99","iconScalePct":"abc","scrollEffect":"NOPE","futureKey":"1"}}"""
        val (prefs, notes) = ConfigBackupCodec.decodeWithNotes(json)
        assertEquals(mapOf(HomeGesture.PINCH_IN to GestureBinding(GestureAction.OPEN_SEARCH)), prefs.gestures)
        assertEquals(listOf("ok"), prefs.customShortcuts!!.map { it.name })
        assertEquals(HomeLayoutConfig.DOCK_ICONS.last, prefs.homeLook!!.dockIcons)
        assertEquals(HomeLayoutConfig().iconScalePct, prefs.homeLook!!.iconScalePct)
        assertTrue(notes.any { it.startsWith("gestures:") })
        assertTrue(notes.any { it.startsWith("customShortcuts:") })
    }

    @Test
    fun aShortcutWhoseLinkHoldsAKeyStaysOutOfTheFile() {
        val leaky = CustomShortcut("site", "https://api.example.com/search?q=%s&api_key=abc123")
        val json = ConfigBackupCodec.exportJson(LauncherPreferences(customShortcuts = listOf(wiki, leaky)))
        assertFalse(json.contains("abc123"))
        assertEquals(listOf(wiki), ConfigBackupCodec.decode(json).customShortcuts)
    }

    @Test
    fun previewNamesWhatChanges() {
        val lines =
            ConfigBackupDiff.of(
                LauncherPreferences(gestures = emptyMap(), customShortcuts = emptyList(), homeLook = HomeLayoutConfig()),
                LauncherPreferences(gestures = gestures, customShortcuts = listOf(wiki), homeLook = look),
            )
        assertTrue(lines.single { it.field == "Gestures" }.summary.contains("added Double-tap"))
        assertTrue(lines.single { it.field == "Your search shortcuts" }.summary.contains("added wiki"))
        assertTrue(lines.single { it.field == "Home look" }.summary.contains("dockIcons 5 → 6"))
    }

    @Test
    fun dockPagesRoundTripsThroughBackupAndDefaultsToOneForOlderBackups() {
        val multiPage = HomeLayoutConfig(dockIcons = 6, dockPages = 3)
        val json = ConfigBackupCodec.exportJson(LauncherPreferences(homeLook = multiPage))
        val back = ConfigBackupCodec.decode(json)
        assertEquals(6, back.homeLook!!.dockIcons)
        assertEquals(3, back.homeLook!!.dockPages)

        val oldJson = """{"schemaVersion":1,"homeLook":{"dockIcons":"5","dockRows":"1"}}"""
        val old = ConfigBackupCodec.decode(oldJson)
        assertEquals(1, old.homeLook!!.dockPages)

        val diff = ConfigBackupDiff.of(
            LauncherPreferences(homeLook = HomeLayoutConfig()),
            LauncherPreferences(homeLook = multiPage),
        )
        assertTrue(diff.single { it.field == "Home look" }.summary.contains("dockPages 1 → 3"))
    }
}
