package com.victorious.launch.core

import com.victorious.launch.mods.FrameworkEvidenceState
import com.victorious.launch.mods.FrameworkSnapshot
import com.victorious.launch.mods.ModificationCenter
import com.victorious.launch.mods.ModificationRoute
import com.victorious.launch.mods.ModsTool
import com.victorious.launch.mods.VictorRootInstallState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModificationCenterTest {
    private val pinnedCert = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"
    private val wrongCert = "11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11:11"
    private val now = 1_766_700_000_000L
    private val hourMs = 60L * 60L * 1000L

    @Test
    fun victorRootAbsentCannotHandOff() {
        val check = ModificationCenter.checkVictorRoot(installed = false, certs = emptyList(), versionCode = null)
        assertEquals(VictorRootInstallState.ABSENT, check.state)
        assertFalse(check.canHandOff)
        assertEquals("Not installed", check.statusLabel())
        assertTrue(check.detailLine().contains("Standalone Mods"))
    }

    @Test
    fun victorRootMismatchedCertIsBlocked() {
        val check =
            ModificationCenter.checkVictorRoot(
                installed = true,
                certs = listOf(wrongCert),
                versionCode = 12L,
                versionName = "0.12.0",
                extraPins = listOf(pinnedCert),
            )
        assertEquals(VictorRootInstallState.MISMATCHED, check.state)
        assertFalse(check.canHandOff)
        assertEquals("Signature unverified", check.statusLabel())
        assertTrue(check.detailLine().contains("not pinned"))
    }

    @Test
    fun victorRootOutdatedVersionIsFlagged() {
        val check =
            ModificationCenter.checkVictorRoot(
                installed = true,
                certs = listOf(pinnedCert),
                versionCode = 11L,
                versionName = "0.11.0",
                extraPins = listOf(pinnedCert),
            )
        assertEquals(VictorRootInstallState.OUTDATED, check.state)
        assertFalse(check.canHandOff)
        assertEquals("Update needed", check.statusLabel())
        assertTrue(check.detailLine().contains("0.11.0"))
    }

    @Test
    fun victorRootVerifiedAllowsHandOff() {
        val check =
            ModificationCenter.checkVictorRoot(
                installed = true,
                certs = listOf(pinnedCert.lowercase()),
                versionCode = 12L,
                versionName = "0.12.0",
                extraPins = listOf(pinnedCert),
            )
        assertEquals(VictorRootInstallState.VERIFIED, check.state)
        assertTrue(check.canHandOff)
        assertEquals("Verified", check.statusLabel())
        assertTrue(check.detailLine().contains("0.12.0"))
    }

    @Test
    fun missingFrameworkEvidenceDisplaysUnknown() {
        val view = ModificationCenter.evaluateFrameworkStatus(null, nowMs = now, currentBootCount = 5)
        assertEquals(FrameworkEvidenceState.MISSING, view.state)
        assertEquals(ModificationCenter.UNKNOWN_LABEL, view.displayStatus)
        assertTrue(view.isUnknown)
        assertNull(view.verifiedAtMs)
    }

    @Test
    fun deniedFrameworkEvidenceDisplaysUnknown() {
        val snap = FrameworkSnapshot("Vector-V manager", "Magisk", now - hourMs, bootCount = 5, denied = true)
        val view = ModificationCenter.evaluateFrameworkStatus(snap, nowMs = now, currentBootCount = 5)
        assertEquals(FrameworkEvidenceState.DENIED, view.state)
        assertEquals(ModificationCenter.UNKNOWN_LABEL, view.displayStatus)
        assertTrue(view.isUnknown)
        assertNull(view.verifiedAtMs)
    }

    @Test
    fun staleAfterAgeDisplaysUnknown() {
        val snap = FrameworkSnapshot("Vector-V manager", "Magisk", now - 25L * hourMs, bootCount = 5)
        val view = ModificationCenter.evaluateFrameworkStatus(snap, nowMs = now, currentBootCount = 5)
        assertEquals(FrameworkEvidenceState.STALE, view.state)
        assertEquals(ModificationCenter.UNKNOWN_LABEL, view.displayStatus)
        assertNull(view.verifiedAtMs)
    }

    @Test
    fun staleAfterRebootDisplaysUnknown() {
        val snap = FrameworkSnapshot("Vector-V manager", "KernelSU", now - hourMs, bootCount = 4)
        val view = ModificationCenter.evaluateFrameworkStatus(snap, nowMs = now, currentBootCount = 5)
        assertEquals(FrameworkEvidenceState.STALE, view.state)
        assertEquals(ModificationCenter.UNKNOWN_LABEL, view.displayStatus)
        assertTrue(view.reason.contains("rebooted", ignoreCase = true))
    }

    @Test
    fun futureClockTimestampDisplaysUnknown() {
        val snap = FrameworkSnapshot("Vector-V manager", "Magisk", now + hourMs, bootCount = 5)
        val view = ModificationCenter.evaluateFrameworkStatus(snap, nowMs = now, currentBootCount = 5)
        assertEquals(FrameworkEvidenceState.STALE, view.state)
        assertEquals(ModificationCenter.UNKNOWN_LABEL, view.displayStatus)
    }

    @Test
    fun freshSameBootEvidenceDisplaysFrameworkAndTimestamp() {
        val ts = now - 2L * hourMs
        val snap = FrameworkSnapshot("Vector-V manager", "Magisk", ts, bootCount = 5)
        val view = ModificationCenter.evaluateFrameworkStatus(snap, nowMs = now, currentBootCount = 5)
        assertEquals(FrameworkEvidenceState.VERIFIED, view.state)
        assertFalse(view.isUnknown)
        assertEquals("Vector-V manager · Magisk", view.displayStatus)
        assertEquals(ts, view.verifiedAtMs)
    }

    @Test
    fun systemRoutePrefersVectorVThenVerifiedVictorRootAndBlocksUnverified() {
        val verifiedVr = ModificationCenter.checkVictorRoot(true, listOf(pinnedCert), 12L, "0.12.0", listOf(pinnedCert))
        val mismatchedVr = ModificationCenter.checkVictorRoot(true, listOf(wrongCert), 12L, "0.12.0", listOf(pinnedCert))

        val withVector =
            ModificationCenter.planRoute(
                ModificationRoute.SYSTEM_VECTOR_V,
                sdkInt = 35,
                installedPackages = setOf("org.matrix.vector.manager", ModificationCenter.VICTORROOT_PACKAGE),
                victorRoot = verifiedVr,
            )
        assertTrue(withVector.supportedByApi)
        assertEquals("org.matrix.vector.manager", withVector.targetPackage)
        assertEquals("Open Vector-V", withVector.targetLabel)

        val onlyVerifiedVr =
            ModificationCenter.planRoute(
                ModificationRoute.SYSTEM_VECTOR_V,
                sdkInt = 35,
                installedPackages = setOf(ModificationCenter.VICTORROOT_PACKAGE),
                victorRoot = verifiedVr,
            )
        assertEquals(ModificationCenter.VICTORROOT_PACKAGE, onlyVerifiedVr.targetPackage)
        assertEquals("Open VictorRoot", onlyVerifiedVr.targetLabel)

        val onlyMismatchedVr =
            ModificationCenter.planRoute(
                ModificationRoute.SYSTEM_VECTOR_V,
                sdkInt = 35,
                installedPackages = setOf(ModificationCenter.VICTORROOT_PACKAGE),
                victorRoot = mismatchedVr,
            )
        assertNull(onlyMismatchedVr.targetPackage)
        assertEquals("Use Vector-V card below", onlyMismatchedVr.targetLabel)

        val oldApi =
            ModificationCenter.planRoute(
                ModificationRoute.SYSTEM_VECTOR_V,
                sdkInt = 26,
                installedPackages = setOf("org.matrix.vector.manager"),
                victorRoot = verifiedVr,
            )
        assertFalse(oldApi.supportedByApi)
        assertNull(oldApi.targetPackage)
    }

    @Test
    fun rootlessRouteTargetsLspatchVAndChecksApiBounds() {
        val absentVr = ModificationCenter.checkVictorRoot(false, emptyList(), null)
        val ok =
            ModificationCenter.planRoute(
                ModificationRoute.ROOTLESS_LSPATCH_V,
                sdkInt = 34,
                installedPackages = setOf("org.lsposed.lspatch"),
                victorRoot = absentVr,
            )
        assertTrue(ok.supportedByApi)
        assertEquals("org.lsposed.lspatch", ok.targetPackage)
        assertEquals("Open LSPatch-V", ok.targetLabel)
        assertTrue(ok.guidance.contains("LSPatch-V"))

        val tooOld =
            ModificationCenter.planRoute(
                ModificationRoute.ROOTLESS_LSPATCH_V,
                sdkInt = 27,
                installedPackages = setOf("org.lsposed.lspatch"),
                victorRoot = absentVr,
            )
        assertFalse(tooOld.supportedByApi)
        assertNull(tooOld.targetPackage)

        val futureApi =
            ModificationCenter.planRoute(
                ModificationRoute.ROOTLESS_LSPATCH_V,
                sdkInt = 38,
                installedPackages = emptySet(),
                victorRoot = absentVr,
            )
        assertTrue(futureApi.supportedByApi)
        assertTrue(futureApi.guidance.contains("beyond the documented range"))
    }

    @Test
    fun getoAndMmrlRemainIndependentTools() {
        assertEquals(listOf(ModsTool.GETO, ModsTool.MMRL), ModificationCenter.INDEPENDENT_TOOLS)
        assertNotNull(ModificationCenter.UNKNOWN_LABEL)
    }
}
