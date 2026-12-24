package com.victorious.launch.core

import com.victorious.launch.core.launcher.MenuFit
import com.victorious.launch.core.protocol.ControllerPairCheck
import com.victorious.launch.core.protocol.ControllerPairing
import com.victorious.launch.core.protocol.TrustedPeers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerPairingTest {
    private val pinned = TrustedPeers.CONTROLLER_DEBUG_CERT_SHA256
    private val other = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"
    private val pkg = TrustedPeers.CONTROLLER_PACKAGE

    @Test
    fun notInstalled() {
        assertEquals(ControllerPairCheck.NotInstalled, ControllerPairing.check(false, emptyList(), null))
    }

    @Test
    fun pinnedKeyNeedsNoPairingEvenInLowerCase() {
        val check = ControllerPairing.check(true, listOf(pinned.replace(":", "").lowercase()), null)
        assertTrue(check is ControllerPairCheck.Pinned)
    }

    @Test
    fun otherKeyIsUnpinnedAndShowsBothKeys() {
        val check = ControllerPairing.check(true, listOf(other), null) as ControllerPairCheck.Unpinned
        assertEquals(other, check.seen)
        assertEquals(pinned, check.expected)
        assertNull(check.pairedButChanged)
    }

    @Test
    fun pairedKeyIsTrustedOnDevice() {
        val check = ControllerPairing.check(true, listOf(other), pkg to other.lowercase())
        assertTrue(check is ControllerPairCheck.PairedOnDevice)
    }

    @Test
    fun pairedRowForAnotherKeyReportsTheChange() {
        val third = other.replace("AA", "AB")
        val check = ControllerPairing.check(true, listOf(other), pkg to third) as ControllerPairCheck.Unpinned
        assertEquals(third, check.pairedButChanged)
        assertTrue(ControllerPairing.describe(check).contains("changed"))
    }

    @Test
    fun zeroOrSeveralSignersAreNeverTrusted() {
        assertEquals(ControllerPairCheck.UnreadableSigner(0), ControllerPairing.check(true, emptyList(), null))
        assertEquals(ControllerPairCheck.UnreadableSigner(2), ControllerPairing.check(true, listOf(pinned, other), pkg to other))
    }

    @Test
    fun aPairingRowForAnotherPackageOrTbdDoesNotCount() {
        assertTrue(ControllerPairing.check(true, listOf(other), "com.evil" to other) is ControllerPairCheck.Unpinned)
        assertTrue(ControllerPairing.check(true, listOf(other), pkg to "TBD") is ControllerPairCheck.Unpinned)
    }

    @Test
    fun menuFitLeavesRoomForBarsAndMargins() {
        assertEquals(800f - 24f - 48f - 96f, MenuFit.maxHeightDp(800f, 24f, 48f), 0.01f)
        assertEquals(MenuFit.MIN_HEIGHT_DP, MenuFit.maxHeightDp(200f, 24f, 48f), 0.01f)
        assertEquals(800f - 96f, MenuFit.maxHeightDp(800f, -5f, -5f), 0.01f)
    }
}
