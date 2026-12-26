package com.victorious.launch

import android.app.Application
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import com.victorious.launch.core.launcher.DockEdit
import com.victorious.launch.core.launcher.DrawerModel
import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.mods.FrameworkEvidenceState
import com.victorious.launch.mods.ModificationCenter
import com.victorious.launch.mods.ModificationCenterStore
import com.victorious.launch.mods.ModsTool
import com.victorious.launch.mods.VictorRootInspector
import com.victorious.launch.mods.VictorRootInstallState
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.security.SigningCerts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Tests Modification Center integration across absent, mismatched, outdated and verified
 * VictorRoot installations, and verifies Home, dock, app drawer, Geto and MMRL stay usable.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ModificationCenterWiringTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val trustedBytes = "victorroot-pinned-test-cert".toByteArray()
    private val strangerBytes = "stranger-unpinned-test-cert".toByteArray()
    private val trustedSha256 get() = SigningCerts.sha256Colon(trustedBytes)
    private val extraPins get() = mapOf(ModificationCenter.VICTORROOT_PACKAGE to listOf(trustedSha256))

    @Suppress("DEPRECATION")
    private fun installVictorRoot(certBytes: ByteArray, versionCode: Long, versionName: String) {
        val pm = shadowOf(app.packageManager)
        val info =
            PackageInfo().apply {
                packageName = ModificationCenter.VICTORROOT_PACKAGE
                longVersionCode = versionCode
                this.versionName = versionName
                val sig = Signature(certBytes)
                signatures = arrayOf(sig)
                signingInfo = SigningInfo()
                shadowOf(signingInfo).setSignatures(arrayOf(sig))
            }
        pm.installPackage(info)
    }

    private fun assertHomeDockDrawerAndIndependentToolsUsable() {
        // Home layout remains valid and configurable.
        val home = HomeLayoutConfig()
        assertTrue(home.drawerColumns >= 4)
        assertTrue(home.homeRows >= 4)

        // Dock editing remains functional.
        val dock = listOf("com.android.dialer", "com.android.settings")
        val moved = DockEdit.move(dock, "com.android.dialer", 1, shown = dock.toSet())
        assertEquals(listOf("com.android.settings", "com.android.dialer"), moved)

        // App drawer filtering remains functional.
        val apps = listOf("com.android.settings", "ai.droidcommand.app")
        val visible = DrawerModel.visible(apps, hidden = setOf("ai.droidcommand.app"), showHidden = false)
        assertEquals(listOf("com.android.settings"), visible)

        // Geto and MMRL toggles remain independent of VictorRoot state.
        val settings = AppSettings(app)
        settings.setModEnabled(ModsTool.GETO, true)
        settings.setModEnabled(ModsTool.MMRL, true)
        assertTrue(settings.isModEnabled(ModsTool.GETO))
        assertTrue(settings.isModEnabled(ModsTool.MMRL))
        settings.setModEnabled(ModsTool.GETO, false)
        assertFalse(settings.isModEnabled(ModsTool.GETO))
        assertTrue(settings.isModEnabled(ModsTool.MMRL))
    }

    @Test
    fun absentVictorRootKeepsLauncherAndStandaloneToolsUsable() {
        val check = VictorRootInspector.inspect(app.packageManager, extraPins)
        assertEquals(VictorRootInstallState.ABSENT, check.state)
        assertFalse(check.canHandOff)
        assertHomeDockDrawerAndIndependentToolsUsable()
    }

    @Test
    fun mismatchedVictorRootIsBlockedAndKeepsLauncherUsable() {
        installVictorRoot(strangerBytes, versionCode = 12L, versionName = "0.12.0")
        val check = VictorRootInspector.inspect(app.packageManager, extraPins)
        assertEquals(VictorRootInstallState.MISMATCHED, check.state)
        assertFalse(check.canHandOff)
        assertHomeDockDrawerAndIndependentToolsUsable()
    }

    @Test
    fun outdatedVictorRootIsFlaggedAndKeepsLauncherUsable() {
        installVictorRoot(trustedBytes, versionCode = 11L, versionName = "0.11.0")
        val check = VictorRootInspector.inspect(app.packageManager, extraPins)
        assertEquals(VictorRootInstallState.OUTDATED, check.state)
        assertFalse(check.canHandOff)
        assertHomeDockDrawerAndIndependentToolsUsable()
    }

    @Test
    fun verifiedVictorRootAllowsHandOffAndKeepsLauncherUsable() {
        installVictorRoot(trustedBytes, versionCode = 12L, versionName = "0.12.0")
        val check = VictorRootInspector.inspect(app.packageManager, extraPins)
        assertEquals(VictorRootInstallState.VERIFIED, check.state)
        assertTrue(check.canHandOff)
        assertHomeDockDrawerAndIndependentToolsUsable()
    }

    @Test
    fun storeReportsUnknownWhenMissingDeniedOrRebooted() {
        val store = ModificationCenterStore(app)
        val now = 1_766_700_000_000L

        assertNull(store.readSnapshot())
        val missing = ModificationCenter.evaluateFrameworkStatus(store.readSnapshot(), now, currentBootCount = 3)
        assertEquals(FrameworkEvidenceState.MISSING, missing.state)
        assertEquals(ModificationCenter.UNKNOWN_LABEL, missing.displayStatus)

        store.recordVerified("Vector-V manager", "Magisk", now - 60_000L, bootCount = 3)
        val verified = ModificationCenter.evaluateFrameworkStatus(store.readSnapshot(), now, currentBootCount = 3)
        assertEquals(FrameworkEvidenceState.VERIFIED, verified.state)
        assertEquals("Vector-V manager · Magisk", verified.displayStatus)

        val afterReboot = ModificationCenter.evaluateFrameworkStatus(store.readSnapshot(), now, currentBootCount = 4)
        assertEquals(FrameworkEvidenceState.STALE, afterReboot.state)
        assertEquals(ModificationCenter.UNKNOWN_LABEL, afterReboot.displayStatus)

        store.recordDenied(now, bootCount = 4)
        val denied = ModificationCenter.evaluateFrameworkStatus(store.readSnapshot(), now, currentBootCount = 4)
        assertEquals(FrameworkEvidenceState.DENIED, denied.state)
        assertEquals(ModificationCenter.UNKNOWN_LABEL, denied.displayStatus)
    }
}
