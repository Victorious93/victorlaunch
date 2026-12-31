package com.victorious.launch.core

import com.victorious.launch.core.island.IslandCommand
import com.victorious.launch.core.island.IslandCommands
import com.victorious.launch.core.island.IslandFirewall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class IslandFirewallTest {
    private val self = "com.victorious.launch"

    @Test
    fun cleansThePick() {
        val picked = listOf(" com.example.game ", "com.example.game", self, "bad name", "org.fdroid.fdroid", "x")
        assertEquals(listOf("com.example.game", "org.fdroid.fdroid"), IslandFirewall.clean(picked, self))
        assertEquals(IslandFirewall.MAX_APPS, IslandFirewall.clean((1..300).map { "com.example.app$it" }, self).size)
    }

    @Test
    fun anEmptyPickNeverStartsTheVpn() {
        assertNotNull(IslandFirewall.startProblem(emptyList()))
        assertNull(IslandFirewall.startProblem(listOf("com.example.game")))
    }

    @Test
    fun describesItsState() {
        assertEquals("Island firewall is off. No Island app is blocked.", IslandFirewall.describe(3, running = false))
        assertEquals("Island firewall is on and blocks 1 Island app from the internet.", IslandFirewall.describe(1, running = true))
    }

    @Test
    fun firewallIsAPayloadFreeCommand() {
        val r = IslandCommands.parse("firewall", null, enabled = false, confirmed = false)
        assertEquals(IslandCommand.FIREWALL, r?.command)
        assertNull(r?.let { IslandCommands.check(it) })
    }
}
