package com.victorious.launch.core

import com.victorious.launch.core.fleet.FleetCapabilities
import com.victorious.launch.core.fleet.FleetFeature
import com.victorious.launch.core.fleet.FleetInstallPins
import com.victorious.launch.core.fleet.OwnerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetCapabilitiesTest {
    private val dcCert = FleetInstallPins.INSTALL.getValue(FleetCapabilities.DROIDCOMMAND).first()
    private val strangerCert = "00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF"

    @Test
    fun everyFeatureHasExactlyOneOwner() {
        assertEquals(FleetFeature.entries.toSet(), FleetCapabilities.OWNERS.map { it.feature }.toSet())
        assertEquals(FleetFeature.entries.size, FleetCapabilities.OWNERS.size)
    }

    @Test
    fun pinnedDroidCommandTakesTheAssistant() {
        val s = FleetCapabilities.status(FleetFeature.ASSISTANT, mapOf(FleetCapabilities.DROIDCOMMAND to listOf(dcCert)))
        assertEquals(OwnerState.HANDED_OFF, s.state)
        assertEquals(FleetCapabilities.DROIDCOMMAND, s.packageName)
    }

    @Test
    fun samePackageWithAStrangersCertIsNotTrustedWithData() {
        val s = FleetCapabilities.status(FleetFeature.ASSISTANT, mapOf(FleetCapabilities.DROIDCOMMAND to listOf(strangerCert)))
        assertEquals(OwnerState.UNVERIFIED, s.state)
        assertTrue(s.line().contains("isn't pinned"))
    }

    @Test
    fun aUserPinOnlyVouchesForItsOwnPackage() {
        val installed = mapOf(FleetCapabilities.BROWSER to listOf(strangerCert))
        val wrongPackage = mapOf("com.victorious.sms" to listOf(strangerCert))
        assertEquals(OwnerState.UNVERIFIED, FleetCapabilities.status(FleetFeature.WEB, installed, wrongPackage).state)
        val rightPackage = mapOf(FleetCapabilities.BROWSER to listOf(strangerCert))
        assertEquals(OwnerState.HANDED_OFF, FleetCapabilities.status(FleetFeature.WEB, installed, rightPackage).state)
    }

    @Test
    fun openOnlyHandoffsNeedNoPin() {
        val s = FleetCapabilities.status(FleetFeature.ROOT_MODULES, mapOf(FleetCapabilities.VICTORROOT to listOf(strangerCert)))
        assertEquals(OwnerState.HANDED_OFF, s.state)
    }

    @Test
    fun missingAppKeepsTheBuiltIn() {
        val s = FleetCapabilities.status(FleetFeature.WEB, emptyMap())
        assertEquals(OwnerState.NOT_INSTALLED, s.state)
        assertNull(s.packageName)
        assertTrue(s.line().startsWith("Install Victorious Browser"))
    }

    @Test
    fun dataHandoffsAreTheAssistantAndWebOnly() {
        assertEquals(
            setOf(FleetFeature.ASSISTANT, FleetFeature.WEB),
            FleetCapabilities.OWNERS.filter { it.sendsData }.map { it.feature }.toSet(),
        )
    }
}
