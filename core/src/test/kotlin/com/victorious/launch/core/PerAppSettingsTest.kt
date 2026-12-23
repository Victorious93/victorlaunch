package com.victorious.launch.core

import com.victorious.launch.core.perapp.PerAppNamespace
import com.victorious.launch.core.perapp.PerAppSettings
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class PerAppSettingsTest {
    @Test
    fun profilesRoundTripAndDropBadEntries() {
        var p = PerAppSettings.withChoice(emptyMap(), "com.bank.app", "dev_options", "0")
        p = PerAppSettings.withChoice(p, "com.bank.app", "animations", "0.5")
        p = PerAppSettings.withChoice(p, "com.game", "heads_up", "0")
        // Unknown setting, value not offered, bad package: all ignored.
        p = PerAppSettings.withChoice(p, "com.game", "nope", "1")
        p = PerAppSettings.withChoice(p, "com.game", "heads_up", "9")
        p = PerAppSettings.withChoice(p, "bad pkg", "heads_up", "0")
        val decoded = PerAppSettings.decodeProfiles(PerAppSettings.encodeProfiles(p))
        assertEquals(mapOf("dev_options" to "0", "animations" to "0.5"), decoded["com.bank.app"])
        assertEquals(mapOf("heads_up" to "0"), decoded["com.game"])
        assertEquals(2, decoded.size)
        val cleared = PerAppSettings.withChoice(decoded, "com.game", "heads_up", null)
        assertNull(cleared["com.game"])
        assertTrue(PerAppSettings.decodeProfiles("junk\ncom.x|evil=1;rm").isEmpty())
    }

    @Test
    fun applySkipsKeysAlreadySetAndRecordsBefore() {
        val device = mutableMapOf(
            "development_settings_enabled" to "1",
            "window_animation_scale" to "1.0",
            "transition_animation_scale" to "0.5",
        )
        val plan = PerAppSettings.planApply(
            "com.bank.app",
            mapOf("dev_options" to "0", "animations" to "0.5"),
        ) { _, k -> device[k] }
        val keys = plan.writes.map { it.key }
        assertEquals(listOf("development_settings_enabled", "window_animation_scale", "animator_duration_scale"), keys)
        val animator = plan.snapshot.entries.first { it.key == "animator_duration_scale" }
        assertNull(animator.before)
        assertEquals("0.5", animator.applied)
    }

    @Test
    fun restorePutsBackOnlyWhatStillHoldsOurValue() {
        val device = mutableMapOf("development_settings_enabled" to "1", "heads_up_notifications_enabled" to "1")
        val plan = PerAppSettings.planApply("com.game", mapOf("dev_options" to "0", "heads_up" to "0")) { _, k -> device[k] }
        plan.writes.forEach { device[it.key] = it.value }
        // The user turned pop-ups back on themselves while the app was open.
        device["heads_up_notifications_enabled"] = "1"
        val snap = PerAppSettings.decodeSnapshot(PerAppSettings.encodeSnapshot(plan.snapshot))!!
        val back = PerAppSettings.planRestore(snap) { _, k -> device[k] }
        assertEquals(listOf("development_settings_enabled" to "1"), back.map { it.key to it.value })
    }

    @Test
    fun restoreUsesDefaultWhenKeyHadNoValue() {
        val device = mutableMapOf<String, String>()
        val plan = PerAppSettings.planApply("com.x.y", mapOf("animations" to "0")) { _, k -> device[k] }
        plan.writes.forEach { device[it.key] = it.value }
        val back = PerAppSettings.planRestore(plan.snapshot) { _, k -> device[k] }
        assertEquals(3, back.size)
        assertTrue(back.all { it.value == "1" && it.namespace == PerAppNamespace.GLOBAL })
    }

    @Test
    fun snapshotRejectsKeysOutsideCatalog() {
        val raw = "com.x.y\nGLOBAL|adb_enabled|1|0\nSECURE|install_non_market_apps|0|1\nGLOBAL|adb_enabled|1|0;reboot"
        val snap = PerAppSettings.decodeSnapshot(raw)!!
        assertEquals(listOf("adb_enabled"), snap.entries.map { it.key })
    }
}
