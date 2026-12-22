package com.victorious.launch.security

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.victorious.launch.core.protocol.TrustedPeers
import com.victorious.launch.core.theme.FleetThemeConsumers
import com.victorious.launch.prefs.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ROADMAP L1: an unknown package or a wrong signing certificate is refused by
 * both exported surfaces. Pairing and pins go through the real [AppSettings]
 * that BridgeService and FleetThemeProvider read.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27, 34], application = Application::class)
class ExportedCallerGateTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val pm = app.packageManager
    private val settings = AppSettings(app)
    private val certA = TestPackages.sha256Colon(TestPackages.CERT_A)
    private val certB = TestPackages.sha256Colon(TestPackages.CERT_B)

    private fun themeRead(pkg: String?, pins: () -> Map<String, List<String>> = settings::themeExtraPins): String =
        ExportedCallerGate.requireThemeReader(pm, pkg, SELF, pins)

    // ---- Fleet theme provider ----

    @Test
    fun themeRefusesMissingCallingPackage() {
        var pinsRead = false
        val e = assertThrows(SecurityException::class.java) { themeRead(null) { pinsRead = true; emptyMap() } }
        assertEquals("missing calling package", e.message)
        assertFalse("pins must not be read without a caller", pinsRead)
    }

    @Test
    fun themeRefusesUnknownPackage() {
        TestPackages.install(pm, PEER, TestPackages.CERT_A)
        assertThrows(SecurityException::class.java) { themeRead(PEER) }
    }

    @Test
    fun themeRefusesFleetPackageNameWithWrongCert() {
        TestPackages.install(pm, FleetThemeConsumers.MESH, TestPackages.CERT_A)
        assertThrows(SecurityException::class.java) { themeRead(FleetThemeConsumers.MESH) }
    }

    @Test
    fun themeRefusesPinnedPackageSignedWithAnotherCert() {
        TestPackages.install(pm, PEER, TestPackages.CERT_A)
        settings.putSharePin(PEER, certB)
        assertThrows(SecurityException::class.java) { themeRead(PEER) }
    }

    @Test
    fun themeRefusesPinnedNameThatIsNotInstalled() {
        settings.putSharePin(PEER, certA)
        assertThrows(SecurityException::class.java) { themeRead(PEER) }
    }

    @Test
    fun themeRefusesRightCertUnderAnotherPackageName() {
        TestPackages.install(pm, OTHER, TestPackages.CERT_A)
        settings.putSharePin(PEER, certA)
        assertThrows(SecurityException::class.java) { themeRead(OTHER) }
    }

    @Test
    fun themeAllowsPinnedPackageWithMatchingCert() {
        TestPackages.install(pm, PEER, TestPackages.CERT_A)
        settings.putSharePin(PEER, certA)
        assertEquals(PEER, themeRead(PEER))
    }

    @Test
    fun themeAllowsPairedControllerWithMatchingCert() {
        TestPackages.install(pm, PEER, TestPackages.CERT_A)
        settings.pairController(PEER, certA)
        assertEquals(PEER, themeRead(PEER))
    }

    @Test
    fun themeAllowsItself() {
        assertEquals(SELF, themeRead(SELF) { emptyMap() })
    }

    // ---- Bridge service ----

    private fun bridge(uid: Int) = ExportedCallerGate.bridgeCaller(pm, uid, settings::isCallerPaired)

    @Test
    fun bridgeUnknownSenderUidIsNeitherPairedNorPinned() {
        val caller = bridge(-1)
        assertEquals(emptyList<String>(), caller.packages)
        assertEquals("", caller.sourceNodeRef)
        assertFalse(caller.paired)
        assertFalse(caller.pinnedController)
    }

    @Test
    fun bridgeUidWithNoPackagesIsNeitherPairedNorPinned() {
        val caller = bridge(UID)
        assertFalse(caller.paired)
        assertFalse(caller.pinnedController)
    }

    @Test
    fun bridgeRefusesUnknownPackage() {
        TestPackages.install(pm, PEER, TestPackages.CERT_A)
        TestPackages.mapUid(pm, UID, PEER)

        val caller = bridge(UID)

        assertEquals(PEER, caller.sourceNodeRef)
        assertFalse(caller.paired)
        assertFalse(caller.pinnedController)
    }

    @Test
    fun bridgeRefusesPairedPackageSignedWithAnotherCert() {
        TestPackages.install(pm, PEER, TestPackages.CERT_A)
        TestPackages.mapUid(pm, UID, PEER)
        settings.pairController(PEER, certB)

        assertFalse(bridge(UID).paired)
    }

    @Test
    fun bridgeRefusesControllerPackageNameWithWrongCert() {
        TestPackages.install(pm, TrustedPeers.CONTROLLER_PACKAGE, TestPackages.CERT_A)
        TestPackages.mapUid(pm, UID, TrustedPeers.CONTROLLER_PACKAGE)

        val caller = bridge(UID)

        assertFalse(caller.paired)
        assertFalse(caller.pinnedController)
    }

    @Test
    fun bridgePairedPackageWithMatchingCertIsPairedButNotPinned() {
        TestPackages.install(pm, PEER, TestPackages.CERT_A)
        TestPackages.mapUid(pm, UID, PEER)
        settings.pairController(PEER, certA)

        val caller = bridge(UID)

        assertTrue(caller.paired)
        assertFalse("pairing must not grant pinned-controller full control", caller.pinnedController)
    }

    @Test
    fun bridgeSourceListsSharedUidPackagesSorted() {
        TestPackages.install(pm, PEER, TestPackages.CERT_A)
        TestPackages.install(pm, OTHER, TestPackages.CERT_A)
        TestPackages.mapUid(pm, UID, PEER, OTHER)

        assertEquals("$OTHER,$PEER", bridge(UID).sourceNodeRef)
    }

    private companion object {
        const val SELF = "com.victorious.launch"
        const val PEER = "com.example.peer"
        const val OTHER = "com.example.aaother"
        const val UID = 10_123
    }
}
