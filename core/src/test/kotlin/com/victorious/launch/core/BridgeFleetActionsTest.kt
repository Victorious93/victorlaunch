package com.victorious.launch.core

import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.bridge.BridgeDispatcher
import com.victorious.launch.core.bridge.RunningResult
import com.victorious.launch.core.fleet.FleetActionKind
import com.victorious.launch.core.fleet.FleetPublicAction
import com.victorious.launch.core.protocol.ErrorCategory
import com.victorious.launch.core.protocol.OpKind
import com.victorious.launch.core.protocol.Ops
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeFleetActionsTest {
    private val now = 8_000_000L
    private val nodeId = "victorlaunch-aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
    private val actions =
        listOf(
            FleetPublicAction("open", "Open", "com.victorious.sms", FleetActionKind.OPEN, "android.intent.action.MAIN"),
            FleetPublicAction("sms_compose", "Compose SMS", "com.victorious.sms", FleetActionKind.SENDTO, "android.intent.action.SENDTO", dataUri = "smsto:"),
            FleetPublicAction("mesh_on", "Mesh VPN on", "com.victorious.mesh", FleetActionKind.SHORTCUT, "x", shortcutId = "mesh_connect"),
        )

    private fun envelope(nonce: String): String =
        """
        {"op":"fleet.actions.list","requestId":"req-1","targetNodeRef":"$nodeId","actionRef":"fleet.actions.list",
         "params":{},"nonce":"$nonce","timestampMs":$now,"ttlMs":120000,"destructive":false}
        """.trimIndent()

    private fun dispatcher(locked: List<String> = emptyList()): BridgeDispatcher {
        val host =
            object : com.victorious.launch.core.bridge.LauncherHost by FakeHost(
                nodeId,
                now,
                RunningResult.Unavailable(ErrorCategory.PERMISSION),
                LauncherPreferences(lockedPackages = locked),
            ) {
                override fun fleetActions(): List<FleetPublicAction> = actions
            }
        return BridgeDispatcher(host)
    }

    @Test
    fun isAReadOpAnyPairedCallerCanUse() {
        val d = Ops.descriptor(Ops.FLEET_ACTIONS_LIST)!!
        assertEquals(OpKind.READ, d.kind)
        assertTrue(d.remoteAllowed)
        assertFalse(d.requiresConfirm)
        val resp = dispatcher().handle(envelope("44444444444444444444444444444444"), "com.example.peer", callerPaired = true, externalControlEnabled = false)
        assertTrue(resp.ok)
        val text = resp.result.toString()
        assertTrue(text.contains("\"sms_compose\""))
        assertTrue(text.contains("\"mesh_on\""))
        assertTrue(text.contains("\"kind\":\"sendto\""))
        // No intent data, shortcut ids or activity classes leave the phone.
        assertFalse(text.contains("smsto:"))
        assertFalse(text.contains("mesh_connect"))
    }

    @Test
    fun lockedAppsAreLeftOut() {
        val resp = dispatcher(locked = listOf("com.victorious.sms")).handle(envelope("55555555555555555555555555555555"), "com.example.peer", callerPaired = true, externalControlEnabled = false)
        assertTrue(resp.ok)
        val text = resp.result.toString()
        assertFalse(text.contains("com.victorious.sms"))
        assertTrue(text.contains("com.victorious.mesh"))
    }

    @Test
    fun unpairedCallersAreStillRefused() {
        val resp = dispatcher().handle(envelope("66666666666666666666666666666666"), "evil.pkg", callerPaired = false, externalControlEnabled = false)
        assertFalse(resp.ok)
        assertEquals(ErrorCategory.NOT_PAIRED, resp.error?.category)
    }
}
