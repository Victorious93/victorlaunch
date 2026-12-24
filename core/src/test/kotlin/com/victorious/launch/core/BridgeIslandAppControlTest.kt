package com.victorious.launch.core

import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.bridge.BridgeDispatcher
import com.victorious.launch.core.bridge.RunningResult
import com.victorious.launch.core.island.IslandAppChange
import com.victorious.launch.core.island.IslandCommand
import com.victorious.launch.core.island.IslandCommands
import com.victorious.launch.core.island.IslandPermissions
import com.victorious.launch.core.island.IslandRequest
import com.victorious.launch.core.protocol.ErrorCategory
import com.victorious.launch.core.protocol.OpKind
import com.victorious.launch.core.protocol.Ops
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** island.apps.list / island.app.set / island.app.permission: DroidCommand AI only, every change waits for Allow. */
class BridgeIslandAppControlTest {
    private val now = 9_000_000L
    private val nodeId = "victorlaunch-cccccccccccccccccccccccccccccccc"
    private val controller = "ai.droidcommand.app"
    private val changes = mutableListOf<IslandAppChange>()
    private var n = 0

    private fun env(op: String, params: String, dryRun: Boolean = false): String {
        n++
        return """{"op":"$op","requestId":"r$n","targetNodeRef":"$nodeId","params":{$params},"nonce":"${n.toString().padStart(32, 'a')}",""" +
            """"timestampMs":$now,"ttlMs":120000,"dryRun":$dryRun}"""
    }

    private fun dispatcher() =
        BridgeDispatcher(
            object : com.victorious.launch.core.bridge.LauncherHost by FakeHost(
                nodeId,
                now,
                RunningResult.Unavailable(ErrorCategory.PERMISSION),
                LauncherPreferences(),
            ) {
                override fun islandApps(): JsonObject = buildJsonObject { put("available", true) }

                override fun changeIslandApp(change: IslandAppChange): JsonObject {
                    changes += change
                    return buildJsonObject { put("state", "sent") }
                }
            },
        )

    private fun evalController(d: BridgeDispatcher, raw: String) =
        d.evaluate(raw, controller, true, externalControlEnabled = false, callerIsPinnedController = true)

    private val freeze = "\"package\":\"com.example.chat\",\"action\":\"freeze\""
    private val grantCamera = "\"package\":\"com.example.chat\",\"permission\":\"android.permission.CAMERA\",\"state\":\"denied\""

    @Test
    fun descriptors() {
        assertEquals(OpKind.READ, Ops.descriptor(Ops.ISLAND_APPS_LIST)!!.kind)
        assertTrue(Ops.descriptor(Ops.ISLAND_APP_SET)!!.requiresConfirm)
        assertTrue(Ops.descriptor(Ops.ISLAND_APP_PERMISSION)!!.requiresConfirm)
    }

    @Test
    fun onlyThePinnedControllerMayUseThem() {
        val d = dispatcher()
        listOf(env(Ops.ISLAND_APPS_LIST, ""), env(Ops.ISLAND_APP_SET, freeze), env(Ops.ISLAND_APP_PERMISSION, grantCamera)).forEach { raw ->
            assertEquals(ErrorCategory.UNAUTHORIZED, d.handle(raw, "com.other.peer", callerPaired = true, externalControlEnabled = true).error?.category)
            assertEquals(
                ErrorCategory.UNAUTHORIZED,
                d.handle(raw, controller, callerPaired = true, externalControlEnabled = true, callerIsPinnedController = false).error?.category,
            )
        }
        assertTrue(changes.isEmpty())
    }

    @Test
    fun theControllerCanListIslandApps() {
        val r = dispatcher().handle(env(Ops.ISLAND_APPS_LIST, ""), controller, callerPaired = true, externalControlEnabled = false, callerIsPinnedController = true)
        assertTrue(r.ok)
    }

    @Test
    fun aFreezeWaitsForAllowAndADenyChangesNothing() {
        val d = dispatcher()
        val p = (evalController(d, env(Ops.ISLAND_APP_SET, freeze)) as BridgeDispatcher.Outcome.NeedsConfirm).pending
        assertTrue(p.summary!!.startsWith("Freeze com.example.chat in Island"))
        assertEquals(ErrorCategory.CONFIRMATION_REQUIRED, d.complete(p, approved = false).error?.category)
        assertTrue(changes.isEmpty())
        val again = (evalController(d, env(Ops.ISLAND_APP_SET, freeze)) as BridgeDispatcher.Outcome.NeedsConfirm).pending
        assertTrue(d.complete(again, approved = true).ok)
        assertEquals(IslandCommand.FREEZE, changes.single().command)
    }

    @Test
    fun aPermissionChangeWaitsForAllowAndCarriesThePermission() {
        val d = dispatcher()
        val p = (evalController(d, env(Ops.ISLAND_APP_PERMISSION, grantCamera)) as BridgeDispatcher.Outcome.NeedsConfirm).pending
        assertTrue(p.summary!!.contains("Deny CAMERA"))
        assertTrue(d.complete(p, approved = true).ok)
        val c = changes.single()
        assertEquals("android.permission.CAMERA", c.permission)
        assertEquals("denied", c.grantState)
    }

    @Test
    fun badRequestsAreRefusedBeforeAnyPrompt() {
        val d = dispatcher()
        listOf(
            Ops.ISLAND_APP_SET to "\"package\":\"com.example.chat\",\"action\":\"clone\"",
            Ops.ISLAND_APP_SET to "\"package\":\"com.example.chat\",\"action\":\"wipe\"",
            Ops.ISLAND_APP_SET to "\"package\":\"not a package\",\"action\":\"freeze\"",
            Ops.ISLAND_APP_SET to "\"package\":\"com.victorious.launch\",\"action\":\"hide\"",
            Ops.ISLAND_APP_SET to "$freeze,\"user\":\"0\"",
            Ops.ISLAND_APP_SET to "\"package\":\"com.example.chat\",\"action\":true",
            Ops.ISLAND_APP_PERMISSION to "\"package\":\"com.example.chat\",\"permission\":\"android.permission.WRITE_SECURE_SETTINGS\",\"state\":\"granted\"",
            Ops.ISLAND_APP_PERMISSION to "\"package\":\"com.example.chat\",\"permission\":\"CAMERA\",\"state\":\"granted\"",
            Ops.ISLAND_APP_PERMISSION to "\"package\":\"com.example.chat\",\"permission\":\"android.permission.CAMERA\",\"state\":\"on\"",
        ).forEach { (op, params) ->
            val o = evalController(d, env(op, params))
            assertTrue(params, o is BridgeDispatcher.Outcome.Done)
            assertEquals(params, ErrorCategory.INVALID_PARAMETERS, (o as BridgeDispatcher.Outcome.Done).response.error?.category)
        }
        assertTrue(changes.isEmpty())
    }

    @Test
    fun theWorkProfileCopyChecksThePermissionToo() {
        assertTrue(IslandCommands.check(IslandRequest(IslandCommand.PERMISSION, "com.example.chat", permission = "android.permission.READ_LOGS", grantState = "granted")) != null)
        assertEquals(null, IslandCommands.check(IslandRequest(IslandCommand.PERMISSION, "com.example.chat", permission = "android.permission.CAMERA", grantState = "default")))
        assertTrue(IslandPermissions.ALLOWED.none { it.endsWith("WRITE_SECURE_SETTINGS") || it.endsWith("READ_LOGS") || it.endsWith("DUMP") })
    }
}
