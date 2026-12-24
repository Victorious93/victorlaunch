package com.victorious.launch.core

import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.bridge.BridgeDispatcher
import com.victorious.launch.core.bridge.GateException
import com.victorious.launch.core.bridge.RunningResult
import com.victorious.launch.core.protocol.ErrorCategory
import com.victorious.launch.core.protocol.OpKind
import com.victorious.launch.core.protocol.Ops
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * island.remote_wipe.set and island.wipe: DroidCommand AI only. Turning the remote wipe on or off waits for Allow on
 * the phone; the wipe itself doesn't (a lost phone can't answer), so it must say destructive and is refused while off.
 */
class BridgeIslandRemoteWipeTest {
    private val now = 9_000_000L
    private val nodeId = "victorlaunch-cccccccccccccccccccccccccccccccc"
    private val switched = mutableListOf<Boolean>()
    private val wiped = mutableListOf<String>()
    private var remoteOn = false
    private var nonceN = 0

    private fun env(op: String, params: String, destructive: Boolean = false, dryRun: Boolean = false): String {
        nonceN++
        val nonce = nonceN.toString().padStart(32, 'b')
        return """
            {"op":"$op","requestId":"req-$nonceN","targetNodeRef":"$nodeId","actionRef":"$op",
             "params":{$params},"nonce":"$nonce","timestampMs":$now,"ttlMs":120000,"destructive":$destructive,"dryRun":$dryRun}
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
                override fun islandWipeTimer(): JsonObject =
                    buildJsonObject {
                        put("available", true)
                        put("remote_wipe_enabled", remoteOn)
                    }

                override fun setIslandRemoteWipe(enabled: Boolean): JsonObject {
                    switched += enabled
                    remoteOn = enabled
                    return islandWipeTimer()
                }

                override fun wipeIslandRemotely(wipeId: String): JsonObject {
                    if (!remoteOn) throw GateException(ErrorCategory.CAPABILITY_OFF, "the remote wipe is off on this phone")
                    wiped += wipeId
                    return buildJsonObject {
                        put("wipe_id", wipeId)
                        put("state", "wiping")
                    }
                }
            }
        return BridgeDispatcher(host)
    }

    private val controller = "ai.droidcommand.app"
    private val wipeId = "\"wipe_id\":\"w-0123456789abcdef\""

    private fun asController(d: BridgeDispatcher, raw: String) =
        d.handle(raw, controller, callerPaired = true, externalControlEnabled = false, callerIsPinnedController = true)

    @Test
    fun descriptors() {
        val set = Ops.descriptor(Ops.ISLAND_REMOTE_WIPE_SET)!!
        assertEquals(OpKind.ACTION, set.kind)
        assertTrue(set.requiresConfirm)
        val wipe = Ops.descriptor(Ops.ISLAND_WIPE)!!
        assertEquals(OpKind.DESTRUCTIVE, wipe.kind)
        assertFalse(wipe.requiresConfirm)
    }

    @Test
    fun anyOtherCallerIsRefusedEvenWithExternalControlOn() {
        val d = dispatcher()
        remoteOn = true
        listOf(
            env(Ops.ISLAND_REMOTE_WIPE_SET, "\"enabled\":true"),
            env(Ops.ISLAND_WIPE, wipeId, destructive = true),
        ).forEach { raw ->
            val other = d.handle(raw, "com.other.peer", callerPaired = true, externalControlEnabled = true)
            assertEquals(ErrorCategory.UNAUTHORIZED, other.error?.category)
        }
        // Claiming DroidCommand's package isn't enough: the service must have verified its certificate.
        val forged =
            d.handle(env(Ops.ISLAND_WIPE, wipeId, destructive = true), controller, callerPaired = true, externalControlEnabled = true, callerIsPinnedController = false)
        assertEquals(ErrorCategory.UNAUTHORIZED, forged.error?.category)
        assertTrue(wiped.isEmpty())
        assertTrue(switched.isEmpty())
    }

    @Test
    fun turningItOnWaitsForAllowAndADeclineChangesNothing() {
        val d = dispatcher()
        val o = d.evaluate(env(Ops.ISLAND_REMOTE_WIPE_SET, "\"enabled\":true"), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
        val p = (o as BridgeDispatcher.Outcome.NeedsConfirm).pending
        assertTrue(p.summary!!.contains("without asking"))
        assertEquals(ErrorCategory.CONFIRMATION_REQUIRED, d.complete(p, approved = false).error?.category)
        assertTrue(switched.isEmpty())
        val again = d.evaluate(env(Ops.ISLAND_REMOTE_WIPE_SET, "\"enabled\":true"), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
        assertTrue(d.complete((again as BridgeDispatcher.Outcome.NeedsConfirm).pending, approved = true).ok)
        assertEquals(listOf(true), switched)
    }

    @Test
    fun theWipeIsRefusedWhileTheRemoteWipeIsOff() {
        val r = asController(dispatcher(), env(Ops.ISLAND_WIPE, wipeId, destructive = true))
        assertEquals(ErrorCategory.CAPABILITY_OFF, r.error?.category)
        assertTrue(wiped.isEmpty())
    }

    @Test
    fun onceOnTheControllersWipeRunsWithoutAPrompt() {
        remoteOn = true
        val d = dispatcher()
        val o = d.evaluate(env(Ops.ISLAND_WIPE, wipeId, destructive = true), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
        assertTrue(o is BridgeDispatcher.Outcome.Done)
        assertTrue((o as BridgeDispatcher.Outcome.Done).response.ok)
        assertEquals(listOf("w-0123456789abcdef"), wiped)
    }

    @Test
    fun aWipeThatDoesntSayDestructiveOrHasBadParamsIsRefused() {
        remoteOn = true
        val d = dispatcher()
        listOf(
            env(Ops.ISLAND_WIPE, wipeId, destructive = false),
            env(Ops.ISLAND_WIPE, "", destructive = true),
            env(Ops.ISLAND_WIPE, "\"wipe_id\":\"short\"", destructive = true),
            env(Ops.ISLAND_WIPE, "\"wipe_id\":\"has spaces in it\"", destructive = true),
            env(Ops.ISLAND_WIPE, "\"wipe_id\":12345678", destructive = true),
            env(Ops.ISLAND_WIPE, "$wipeId,\"scope\":\"device\"", destructive = true),
        ).forEach { raw ->
            assertEquals(raw, ErrorCategory.INVALID_PARAMETERS, asController(d, raw).error?.category)
        }
        listOf("", "\"enabled\":\"true\"", "\"enabled\":true,\"x\":1").forEach { params ->
            val o = d.evaluate(env(Ops.ISLAND_REMOTE_WIPE_SET, params), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
            assertEquals(params, ErrorCategory.INVALID_PARAMETERS, (o as BridgeDispatcher.Outcome.Done).response.error?.category)
        }
        assertTrue(wiped.isEmpty())
        assertTrue(switched.isEmpty())
    }

    @Test
    fun dryRunWipesNothing() {
        remoteOn = true
        val r = asController(dispatcher(), env(Ops.ISLAND_WIPE, wipeId, destructive = true, dryRun = true))
        assertTrue(r.ok)
        assertTrue(r.result.toString().contains("\"dryRun\":true"))
        assertTrue(wiped.isEmpty())
    }
}
