package com.victorious.launch.core

import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.bridge.BridgeDispatcher
import com.victorious.launch.core.bridge.RunningResult
import com.victorious.launch.core.island.InactivityWipeSettings
import com.victorious.launch.core.protocol.ErrorCategory
import com.victorious.launch.core.protocol.OpKind
import com.victorious.launch.core.protocol.Ops
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** island.wipe_timer.get / .set: DroidCommand AI only, and every change waits for Allow on the phone. */
class BridgeIslandWipeTimerTest {
    private val now = 9_000_000L
    private val nodeId = "victorlaunch-cccccccccccccccccccccccccccccccc"
    private val applied = mutableListOf<InactivityWipeSettings>()
    private var nonceN = 0

    private fun env(op: String, params: String, dryRun: Boolean = false): String {
        nonceN++
        val nonce = nonceN.toString().padStart(32, 'b')
        return """
            {"op":"$op","requestId":"req-$nonceN","targetNodeRef":"$nodeId","actionRef":"$op",
             "params":{$params},"nonce":"$nonce","timestampMs":$now,"ttlMs":120000,"destructive":false,"dryRun":$dryRun}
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
                override fun islandWipeTimer(): JsonObject = buildJsonObject { put("available", true); put("enabled", applied.lastOrNull()?.enabled ?: false) }

                override fun setIslandWipeTimer(settings: InactivityWipeSettings): JsonObject {
                    applied += settings
                    return islandWipeTimer()
                }
            }
        return BridgeDispatcher(host)
    }

    private val turnOn = "\"enabled\":true,\"timeout_hours\":72"
    private val controller = "ai.droidcommand.app"

    @Test
    fun descriptorsAreAReadAndAnActionThatNeedsConfirm() {
        assertEquals(OpKind.READ, Ops.descriptor(Ops.ISLAND_WIPE_TIMER_GET)!!.kind)
        val set = Ops.descriptor(Ops.ISLAND_WIPE_TIMER_SET)!!
        assertEquals(OpKind.ACTION, set.kind)
        assertTrue(set.requiresConfirm)
    }

    @Test
    fun anyOtherPairedAppIsRefusedEvenWithExternalControlOn() {
        val d = dispatcher()
        listOf(Ops.ISLAND_WIPE_TIMER_GET to "", Ops.ISLAND_WIPE_TIMER_SET to turnOn).forEach { (op, params) ->
            val r = d.handle(env(op, params), "com.other.peer", callerPaired = true, externalControlEnabled = true)
            assertEquals(op, ErrorCategory.UNAUTHORIZED, r.error?.category)
        }
        // A request that only claims to come from DroidCommand isn't the pinned controller unless the service verified it.
        val forged = d.handle(env(Ops.ISLAND_WIPE_TIMER_SET, turnOn), controller, callerPaired = true, externalControlEnabled = true, callerIsPinnedController = false)
        assertEquals(ErrorCategory.UNAUTHORIZED, forged.error?.category)
        assertTrue(applied.isEmpty())
    }

    @Test
    fun theControllerCanReadTheState() {
        val r = dispatcher().handle(env(Ops.ISLAND_WIPE_TIMER_GET, ""), controller, callerPaired = true, externalControlEnabled = false, callerIsPinnedController = true)
        assertTrue(r.ok)
        assertTrue(r.result.toString().contains("\"available\":true"))
    }

    @Test
    fun aChangeFromTheControllerWaitsForAllowAndAppliesOnlyAfterIt() {
        val d = dispatcher()
        val o = d.evaluate(env(Ops.ISLAND_WIPE_TIMER_SET, turnOn), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
        val p = (o as BridgeDispatcher.Outcome.NeedsConfirm).pending
        assertTrue(p.summary!!.contains("72 hours"))
        assertTrue(applied.isEmpty())
        assertTrue(d.complete(p, approved = true).ok)
        assertEquals(listOf(InactivityWipeSettings(true, 72L * InactivityWipeSettings.HOUR_MS)), applied)
    }

    @Test
    fun turningItOffAlsoWaitsForAllowAndADeclineChangesNothing() {
        val d = dispatcher()
        val off = d.evaluate(env(Ops.ISLAND_WIPE_TIMER_SET, "\"enabled\":false"), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
        val p = (off as BridgeDispatcher.Outcome.NeedsConfirm).pending
        assertTrue(p.summary!!.contains("Turn off"))
        assertEquals(ErrorCategory.CONFIRMATION_REQUIRED, d.complete(p, approved = false).error?.category)
        assertTrue(applied.isEmpty())
    }

    @Test
    fun badSettingsAreRefusedBeforeAnyPrompt() {
        val d = dispatcher()
        listOf(
            "",
            "\"enabled\":\"true\"",
            "\"enabled\":true,\"timeout_hours\":1",
            "\"enabled\":true,\"timeout_hours\":721",
            "\"enabled\":true,\"timeout_hours\":2.5",
            "\"enabled\":true,\"timeout_hours\":\"72\"",
            "\"enabled\":true,\"wipe_now\":true",
        ).forEach { params ->
            val o = d.evaluate(env(Ops.ISLAND_WIPE_TIMER_SET, params), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
            assertTrue(params, o is BridgeDispatcher.Outcome.Done)
            assertEquals(params, ErrorCategory.INVALID_PARAMETERS, (o as BridgeDispatcher.Outcome.Done).response.error?.category)
        }
        assertTrue(applied.isEmpty())
    }

    @Test
    fun dryRunChecksWithoutApplying() {
        val r = dispatcher().handle(env(Ops.ISLAND_WIPE_TIMER_SET, turnOn, dryRun = true), controller, callerPaired = true, externalControlEnabled = false, callerIsPinnedController = true)
        assertTrue(r.ok)
        assertTrue(r.result.toString().contains("\"dryRun\":true"))
        assertTrue(applied.isEmpty())
    }
}
