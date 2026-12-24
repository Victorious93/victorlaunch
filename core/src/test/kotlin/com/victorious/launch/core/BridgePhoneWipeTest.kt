package com.victorious.launch.core

import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.bridge.BridgeDispatcher
import com.victorious.launch.core.bridge.GateException
import com.victorious.launch.core.bridge.RunningResult
import com.victorious.launch.core.island.PhoneWipe
import com.victorious.launch.core.island.PhoneWipeSettings
import com.victorious.launch.core.protocol.ErrorCategory
import com.victorious.launch.core.protocol.OpKind
import com.victorious.launch.core.protocol.Ops
import com.victorious.launch.core.protocol.RemoteActionPolicy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** phone.wipe.set and phone.wipe: DroidCommand AI only, Allow to change, refused while off, destructive and exact params. */
class BridgePhoneWipeTest {
    private val now = 9_000_000L
    private val nodeId = "victorlaunch-dddddddddddddddddddddddddddddddd"
    private val set = mutableListOf<PhoneWipeSettings>()
    private val wiped = mutableListOf<String>()
    private var on = false
    private var n = 0
    private val controller = "ai.droidcommand.app"
    private val wipeId = "\"wipe_id\":\"w-0123456789abcdef\""

    private fun env(op: String, params: String, destructive: Boolean = false, dryRun: Boolean = false): String {
        n++
        return """
            {"op":"$op","requestId":"req-$n","targetNodeRef":"$nodeId","actionRef":"$op",
             "params":{$params},"nonce":"${n.toString().padStart(32, 'c')}","timestampMs":$now,"ttlMs":120000,"destructive":$destructive,"dryRun":$dryRun}
        """.trimIndent()
    }

    private fun dispatcher(): BridgeDispatcher {
        val host =
            object : com.victorious.launch.core.bridge.LauncherHost by FakeHost(nodeId, now, RunningResult.Unavailable(ErrorCategory.PERMISSION), LauncherPreferences()) {
                override fun islandWipeTimer(): JsonObject = buildJsonObject { put("phone_wipe_enabled", on) }

                override fun setPhoneWipe(settings: PhoneWipeSettings): JsonObject {
                    set += settings
                    on = settings.enabled
                    return islandWipeTimer()
                }

                override fun wipePhoneRemotely(wipeId: String): JsonObject {
                    if (!on) throw GateException(ErrorCategory.CAPABILITY_OFF, "the whole-phone wipe is off")
                    wiped += wipeId
                    return buildJsonObject { put("state", "wiping") }
                }
            }
        return BridgeDispatcher(host)
    }

    private fun asController(d: BridgeDispatcher, raw: String) =
        d.handle(raw, controller, callerPaired = true, externalControlEnabled = false, callerIsPinnedController = true)

    @Test
    fun descriptorsAndControllerOnly() {
        assertEquals(OpKind.ACTION, Ops.descriptor(Ops.PHONE_WIPE_SET)!!.kind)
        assertTrue(Ops.descriptor(Ops.PHONE_WIPE_SET)!!.requiresConfirm)
        assertEquals(OpKind.DESTRUCTIVE, Ops.descriptor(Ops.PHONE_WIPE)!!.kind)
        assertTrue(Ops.PHONE_WIPE_SET in RemoteActionPolicy.CONTROLLER_ONLY_OPS && Ops.PHONE_WIPE in RemoteActionPolicy.CONTROLLER_ONLY_OPS)
        val d = dispatcher()
        on = true
        for (raw in listOf(env(Ops.PHONE_WIPE_SET, "\"enabled\":true"), env(Ops.PHONE_WIPE, wipeId, destructive = true))) {
            assertEquals(ErrorCategory.UNAUTHORIZED, d.handle(raw, "com.other.peer", callerPaired = true, externalControlEnabled = true).error?.category)
        }
        assertTrue(wiped.isEmpty() && set.isEmpty())
    }

    @Test
    fun turningItOnWaitsForAllowAndSaysEverythingIsErased() {
        val d = dispatcher()
        val o = d.evaluate(env(Ops.PHONE_WIPE_SET, "\"enabled\":true,\"timer\":true"), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
        val p = (o as BridgeDispatcher.Outcome.NeedsConfirm).pending
        assertTrue(p.summary!!.contains("whole phone"))
        assertTrue(p.summary!!.contains("can't be undone"))
        assertEquals(ErrorCategory.CONFIRMATION_REQUIRED, d.complete(p, approved = false).error?.category)
        assertTrue(set.isEmpty())
        val again = d.evaluate(env(Ops.PHONE_WIPE_SET, "\"enabled\":true,\"timer\":true"), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
        assertTrue(d.complete((again as BridgeDispatcher.Outcome.NeedsConfirm).pending, approved = true).ok)
        assertEquals(listOf(PhoneWipeSettings(enabled = true, onTimer = true)), set)
    }

    @Test
    fun theWipeIsRefusedWhileOffAndRunsWithoutAPromptOnceOn() {
        val d = dispatcher()
        assertEquals(ErrorCategory.CAPABILITY_OFF, asController(d, env(Ops.PHONE_WIPE, wipeId, destructive = true)).error?.category)
        on = true
        val o = d.evaluate(env(Ops.PHONE_WIPE, wipeId, destructive = true), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
        assertTrue((o as BridgeDispatcher.Outcome.Done).response.ok)
        assertEquals(listOf("w-0123456789abcdef"), wiped)
    }

    @Test
    fun badParamsAndMissingDestructiveAreRefused() {
        on = true
        val d = dispatcher()
        listOf(
            env(Ops.PHONE_WIPE, wipeId, destructive = false),
            env(Ops.PHONE_WIPE, "", destructive = true),
            env(Ops.PHONE_WIPE, "\"wipe_id\":\"short\"", destructive = true),
            env(Ops.PHONE_WIPE, "$wipeId,\"scope\":\"phone\"", destructive = true),
        ).forEach { assertEquals(it, ErrorCategory.INVALID_PARAMETERS, asController(d, it).error?.category) }
        listOf("", "\"enabled\":\"true\"", "\"enabled\":false,\"timer\":true", "\"enabled\":true,\"timer\":\"yes\"", "\"enabled\":true,\"x\":1").forEach { params ->
            val o = d.evaluate(env(Ops.PHONE_WIPE_SET, params), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
            assertEquals(params, ErrorCategory.INVALID_PARAMETERS, (o as BridgeDispatcher.Outcome.Done).response.error?.category)
        }
        assertTrue(wiped.isEmpty() && set.isEmpty())
        assertTrue(asController(d, env(Ops.PHONE_WIPE, wipeId, destructive = true, dryRun = true)).result.toString().contains("dryRun"))
        assertTrue(wiped.isEmpty())
    }

    @Test
    fun rootCheckAndCommand() {
        assertTrue(PhoneWipe.isRoot("0\n"))
        assertTrue(PhoneWipe.isRoot("some banner\n0"))
        assertFalse(PhoneWipe.isRoot("10123"))
        assertFalse(PhoneWipe.isRoot(""))
        assertEquals("android.intent.action.FACTORY_RESET", PhoneWipe.FACTORY_RESET[PhoneWipe.FACTORY_RESET.indexOf("-a") + 1])
        assertEquals("android", PhoneWipe.FACTORY_RESET[PhoneWipe.FACTORY_RESET.indexOf("-p") + 1])
    }
}
