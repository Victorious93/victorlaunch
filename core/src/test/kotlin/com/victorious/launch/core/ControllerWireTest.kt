package com.victorious.launch.core

import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.bridge.BridgeDispatcher
import com.victorious.launch.core.bridge.RunningResult
import com.victorious.launch.core.island.InactivityWipeSettings
import com.victorious.launch.core.protocol.BridgeResponse
import com.victorious.launch.core.protocol.ControllerWire
import com.victorious.launch.core.protocol.ErrorCategory
import com.victorious.launch.core.protocol.Ops
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DroidCommand AI's plain bridge frame (its MessengerBridgeClient: `request_id`, `target_node_id: "victorlaunch"`,
 * `operation`, `timeout_ms`, `parameters`, no nonce) is understood, and every reply names `node_id` the way DroidCommand
 * checks it. The wrapped envelope keeps working, and the frame changes nobody's permissions.
 */
class ControllerWireTest {
    private val now = 9_000_000L
    private val nodeId = "victorlaunch-cccccccccccccccccccccccccccccccc"
    private val controller = "ai.droidcommand.app"
    private val applied = mutableListOf<InactivityWipeSettings>()
    private val wiped = mutableListOf<String>()
    private var n = 0

    /** Byte for byte what DroidCommand's MessengerBridgeClient serialises (encodeDefaults = true). */
    private fun plain(op: String, params: String, target: String = "victorlaunch"): String {
        n++
        return """{"protocol_major":1,"request_id":"dca-0000000$n-aaaa-bbbb-cccc-dddddddddddd","target_node_id":"$target",""" +
            """"operation":"$op","timeout_ms":10000,"parameters":{$params}}"""
    }

    private fun dispatcher(): BridgeDispatcher {
        val host =
            object : com.victorious.launch.core.bridge.LauncherHost by FakeHost(
                nodeId,
                now,
                RunningResult.Unavailable(ErrorCategory.PERMISSION),
                LauncherPreferences(),
            ) {
                override fun islandWipeTimer(): JsonObject = buildJsonObject { put("available", true) }

                override fun setIslandWipeTimer(settings: InactivityWipeSettings): JsonObject {
                    applied += settings
                    return islandWipeTimer()
                }

                override fun wipeIslandRemotely(wipeId: String): JsonObject {
                    wiped += wipeId
                    return buildJsonObject { put("state", "wiping") }
                }
            }
        return BridgeDispatcher(host)
    }

    private fun asController(d: BridgeDispatcher, raw: String) =
        d.handle(raw, controller, callerPaired = true, externalControlEnabled = false, callerIsPinnedController = true)

    @Test
    fun aPlainReadFromTheControllerIsAnswered() {
        val r = asController(dispatcher(), plain(Ops.ISLAND_WIPE_TIMER_GET, ""))
        assertTrue(r.error?.toString(), r.ok)
        assertTrue(r.result.toString().contains("\"available\":true"))
    }

    @Test
    fun aPlainChangeCarriesItsParametersAndStillWaitsForAllow() {
        val d = dispatcher()
        val o = d.evaluate(plain(Ops.ISLAND_WIPE_TIMER_SET, "\"enabled\":true,\"timeout_hours\":48"), controller, true, externalControlEnabled = false, callerIsPinnedController = true)
        val p = (o as BridgeDispatcher.Outcome.NeedsConfirm).pending
        assertTrue(p.summary!!.contains("48 hours"))
        assertTrue(applied.isEmpty())
        assertTrue(d.complete(p, approved = true).ok)
        assertEquals(48L * InactivityWipeSettings.HOUR_MS, applied.single().timeoutMs)
    }

    @Test
    fun theSameFrameTwiceIsCaughtAsAReplay() {
        val d = dispatcher()
        val raw = plain(Ops.ISLAND_WIPE_TIMER_GET, "")
        assertTrue(asController(d, raw).ok)
        assertTrue(!asController(d, raw).ok)
    }

    @Test
    fun aPlainFrameChangesNobodysPermissions() {
        val d = dispatcher()
        val other = d.handle(plain(Ops.ISLAND_WIPE_TIMER_GET, ""), "com.other.peer", callerPaired = true, externalControlEnabled = true)
        assertEquals(ErrorCategory.UNAUTHORIZED, other.error?.category)
        // A plain frame can't say destructive, so it can never run island.wipe.
        val wipe = asController(d, plain(Ops.ISLAND_WIPE, "\"wipe_id\":\"w-0123456789\""))
        assertEquals(ErrorCategory.INVALID_PARAMETERS, wipe.error?.category)
        // And it may name only this launcher.
        val elsewhere = asController(d, plain(Ops.ISLAND_WIPE_TIMER_GET, "", target = "victorsms"))
        assertEquals(ErrorCategory.NOT_FOUND, elsewhere.error?.category)
        assertTrue(wiped.isEmpty())
    }

    @Test
    fun theWrappedEnvelopeStillWorksAndCarriesDestructive() {
        val raw =
            """{"protocol_major":1,"request_id":"dca-wrapped-1","target_node_id":"victorlaunch","operation":"${Ops.ISLAND_WIPE}",""" +
                """"timeout_ms":10000,"parameters":{"targetNodeRef":"controller","params":{"wipe_id":"w-0123456789"},""" +
                """"nonce":"${"e".repeat(32)}","timestampMs":$now,"ttlMs":30000,"destructive":true}}"""
        val r = asController(dispatcher(), raw)
        assertTrue(r.error?.toString(), r.ok)
        assertEquals(listOf("w-0123456789"), wiped)
    }

    @Test
    fun repliesNameTheNodeTheWayDroidCommandChecks() {
        val root = Json.parseToJsonElement(plain(Ops.CAPABILITIES_GET, "")).jsonObject
        assertEquals("victorlaunch", ControllerWire.replyNodeId(root, nodeId))
        assertEquals(nodeId, ControllerWire.replyNodeId(buildJsonObject { put("op", "capabilities.get") }, nodeId))
        assertEquals(nodeId, ControllerWire.replyNodeId(null, nodeId))
        val json = BridgeResponse.ok("r1", buildJsonObject { }).toJson("victorlaunch")
        assertEquals("\"victorlaunch\"", json["node_id"].toString())
        assertTrue(BridgeResponse.ok("r1", buildJsonObject { }).toJson()["node_id"] == null)
    }
}
