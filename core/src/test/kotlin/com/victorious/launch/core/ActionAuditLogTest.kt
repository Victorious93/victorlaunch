package com.victorious.launch.core

import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.bridge.ActionAuditEvent
import com.victorious.launch.core.bridge.ActionAuditLog
import com.victorious.launch.core.bridge.BridgeDispatcher
import com.victorious.launch.core.bridge.RunningResult
import com.victorious.launch.core.fleet.FleetActionKind
import com.victorious.launch.core.fleet.FleetPublicAction
import com.victorious.launch.core.protocol.ErrorCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionAuditLogTest {
    private fun event(i: Int) = ActionAuditEvent(i.toLong(), "peer", "app.launch", "req-$i", "n$i", true, "")

    @Test
    fun keepsTheNewestUpToCapacityAndClears() {
        val log = ActionAuditLog(capacity = 3)
        (1..5).forEach { log.record(event(it)) }
        assertEquals(listOf("req-3", "req-4", "req-5"), log.snapshot().map { it.requestId })
        log.clear()
        assertTrue(log.snapshot().isEmpty())
    }

    private val now = 7_000_000L
    private val nodeId = "victorlaunch-cccccccccccccccccccccccccccccccc"
    private var n = 0

    private fun env(op: String, params: String = ""): String {
        n++
        return """
            {"op":"$op","requestId":"req-$n","targetNodeRef":"$nodeId","actionRef":"$op",
             "params":{$params},"nonce":"${n.toString().padStart(32, 'b')}","timestampMs":$now,"ttlMs":120000,"destructive":false}
        """.trimIndent()
    }

    private fun dispatcher(): BridgeDispatcher {
        val host =
            object : com.victorious.launch.core.bridge.LauncherHost by FakeHost(
                nodeId,
                now,
                RunningResult.Unavailable(ErrorCategory.PERMISSION),
                LauncherPreferences(),
            ) {
                override fun fleetActions(): List<FleetPublicAction> =
                    listOf(FleetPublicAction("open", "Open", "com.victorious.sms", FleetActionKind.OPEN, "android.intent.action.MAIN"))

                override fun openFleetAction(action: FleetPublicAction): Boolean = true
            }
        return BridgeDispatcher(host)
    }

    @Test
    fun readsAreNotAuditedButActionsAndDenialsAre() {
        val d = dispatcher()
        d.handle(env("fleet.actions.list"), "com.other.peer", callerPaired = true, externalControlEnabled = false)
        assertTrue(d.audit.snapshot().isEmpty())
        val denied = d.handle(env("app.launch", "\"packageName\":\"com.a.b\""), "com.other.peer", callerPaired = true, externalControlEnabled = false)
        assertFalse(denied.ok)
        val last = d.audit.snapshot().last()
        assertEquals("app.launch", last.op)
        assertEquals("com.other.peer", last.sourceNodeRef)
        assertFalse(last.ok)
    }

    @Test
    fun aConfirmedFleetActionLeavesAWaitingAndAFinalEntry() {
        val d = dispatcher()
        val o = d.evaluate(
            env("fleet.action.open", "\"packageName\":\"com.victorious.sms\",\"id\":\"open\""),
            "ai.droidcommand.app", true, externalControlEnabled = false, callerIsPinnedController = true,
        ) as BridgeDispatcher.Outcome.NeedsConfirm
        assertEquals("awaiting_confirm", d.audit.snapshot().last().detail)
        assertTrue(d.complete(o.pending, approved = true).ok)
        val entries = d.audit.snapshot().filter { it.op == "fleet.action.open" }
        assertEquals(2, entries.size)
        assertTrue(entries.last().ok)
        assertEquals(entries.first().requestId, entries.last().requestId)
    }
}
