package com.victorious.launch.core

import com.victorious.launch.core.island.IslandOwner
import com.victorious.launch.core.island.IslandOwnership
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandOwnershipTest {
    private val ours = "com.victorious.launch"

    @Test
    fun readsTheOwnerOfTheWorkProfile() {
        val island = "1 owner:\nUser 10: admin=com.oasisfeng.island/.IslandDeviceAdminReceiver,ProfileOwner\n"
        assertEquals(IslandOwner.OTHER, IslandOwnership.fromDpmOwners(island, 10, ours))
        val mine = "1 owner:\nUser 11: admin=com.victorious.launch/.island.IslandAdminReceiver,ProfileOwner"
        assertEquals(IslandOwner.VICTORLAUNCH, IslandOwnership.fromDpmOwners(mine, 11, ours))
    }

    @Test
    fun anotherUsersOwnerOrNoOutputIsUnknown() {
        val island = "User 10: admin=com.oasisfeng.island/.IslandDeviceAdminReceiver,ProfileOwner"
        assertNull(IslandOwnership.fromDpmOwners(island, 11, ours))
        assertNull(IslandOwnership.fromDpmOwners("no owners", 10, ours))
        assertNull(IslandOwnership.fromDpmOwners("", 10, ours))
    }

    @Test
    fun aProfileVictorLaunchDidNotMakeIsLeftAlone() {
        assertFalse(IslandOwnership.mayUseShizuku(IslandOwner.OTHER))
        assertFalse(IslandOwnership.mayUseShizuku(IslandOwner.UNKNOWN))
        assertTrue(IslandOwnership.mayUseShizuku(IslandOwner.VICTORLAUNCH))
        assertFalse(IslandOwnership.maySendCommand(IslandOwner.OTHER))
        assertTrue(IslandOwnership.maySendCommand(IslandOwner.UNKNOWN))
        assertTrue(IslandOwnership.maySendCommand(IslandOwner.VICTORLAUNCH))
    }
}
