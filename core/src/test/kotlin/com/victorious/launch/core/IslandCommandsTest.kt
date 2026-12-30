package com.victorious.launch.core

import com.victorious.launch.core.island.IslandCommand
import com.victorious.launch.core.island.IslandCommands
import com.victorious.launch.core.island.IslandLock
import com.victorious.launch.core.island.IslandRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandCommandsTest {
    @Test
    fun wireNamesAreStable() {
        // The personal and work-profile copies can run different builds, so these strings must not change.
        assertEquals(
            listOf("clone", "freeze", "unfreeze", "hide", "unhide", "offline", "wipe", "permission", "lock_setup", "wrong_tries", "vault", "firewall"),
            IslandCommand.entries.map { it.wire },
        )
        assertEquals(IslandCommand.FREEZE, IslandCommand.freeze(true))
        assertEquals(IslandCommand.UNFREEZE, IslandCommand.freeze(false))
        assertNull(IslandCommand.fromWire("format"))
        assertNull(IslandCommand.fromWire(null))
    }

    @Test
    fun packageCommandsNeedARealPackageName() {
        assertNull(IslandCommands.check(IslandRequest(IslandCommand.CLONE, "org.telegram.messenger")))
        assertNotNull(IslandCommands.check(IslandRequest(IslandCommand.FREEZE, "")))
        assertNotNull(IslandCommands.check(IslandRequest(IslandCommand.HIDE, "nodots")))
        assertNotNull(IslandCommands.check(IslandRequest(IslandCommand.HIDE, "com.x;rm -rf /")))
        assertNotNull(IslandCommands.check(IslandRequest(IslandCommand.UNHIDE, "com..x")))
        assertNull(IslandCommands.check(IslandRequest(IslandCommand.OFFLINE, "")))
        assertTrue(IslandCommands.isPackageName("com.victorious.launch"))
        assertFalse(IslandCommands.isPackageName("1com.x"))
    }

    @Test
    fun wipeNeedsConfirm() {
        assertNotNull(IslandCommands.check(IslandRequest(IslandCommand.WIPE)))
        assertNull(IslandCommands.check(IslandRequest(IslandCommand.WIPE, confirmed = true)))
    }

    @Test
    fun wrongTriesLimitIsBoundedAndNeedsConfirmToTurnOn() {
        assertNull(IslandCommands.check(IslandRequest(IslandCommand.WRONG_TRIES, count = 0)))
        assertNotNull(IslandCommands.check(IslandRequest(IslandCommand.WRONG_TRIES, count = 10)))
        assertNull(IslandCommands.check(IslandRequest(IslandCommand.WRONG_TRIES, count = 10, confirmed = true)))
        for (bad in listOf(-1, 1, 3, 31, 1000)) {
            assertNotNull("$bad", IslandCommands.check(IslandRequest(IslandCommand.WRONG_TRIES, count = bad, confirmed = true)))
        }
        assertTrue(IslandLock.CHOICES.all { IslandLock.isValidTries(it) })
        assertEquals(10, IslandCommands.parse("wrong_tries", null, false, true, count = 10)!!.count)
        assertNull(IslandCommands.check(IslandRequest(IslandCommand.LOCK_SETUP)))
    }

    @Test
    fun parseTrimsAndRejectsUnknown() {
        val r = IslandCommands.parse("freeze", " com.example.app ", enabled = false, confirmed = false)!!
        assertEquals(IslandCommand.FREEZE, r.command)
        assertEquals("com.example.app", r.packageName)
        assertNull(IslandCommands.parse("reboot", "com.example.app", false, false))
    }
}
