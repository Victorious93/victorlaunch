package com.victorious.launch.core.protocol

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.security.MessageDigest

/**
 * DroidCommand AI's bridge frame, as its `MessengerBridgeClient` sends it: `{protocol_major, request_id, target_node_id,
 * operation, timeout_ms, parameters}`, with the operation's own parameters in `parameters` and no nonce or time. Its
 * catalog names this launcher `victorlaunch`, and it refuses a reply whose `node_id` isn't that name.
 *
 * A frame that carries envelope fields inside `parameters` (`nonce`, `params`, `targetNodeRef`, ...) is the wrapped
 * envelope v1.1 and is read as before. Who may call what doesn't change with the frame: pairing, the pinned
 * controller check and every op's own gate still apply.
 */
object ControllerWire {
    /** DroidCommand AI's catalog id and node id for VictorLaunch. */
    const val CATALOG_NODE_ID = "victorlaunch"

    private val ENVELOPE_KEYS = setOf("nonce", "params", "args", "actionRef", "targetNodeRef", "op", "timestampMs")

    fun isPlainFrame(root: JsonObject, parameters: JsonObject?): Boolean =
        root.containsKey("request_id") &&
            root.containsKey("operation") &&
            root.containsKey("target_node_id") &&
            !root.containsKey("nonce") &&
            (parameters == null || parameters.keys.none { it in ENVELOPE_KEYS })

    /**
     * The nonce for a plain frame: its request id, hashed to 32 hex characters, so a frame sent twice is still caught
     * by the replay guard.
     */
    fun nonceFor(requestId: String): String =
        MessageDigest.getInstance("SHA-256").digest(requestId.toByteArray(Charsets.UTF_8))
            .take(16).joinToString("") { "%02x".format(it) }

    /** A plain frame may name this launcher by DroidCommand's catalog id. */
    fun acceptsTarget(env: Envelope): Boolean = env.controllerPlain && env.targetNodeRef == CATALOG_NODE_ID

    /** The `node_id` to put in a reply: DroidCommand's catalog id when the request used it, else this launcher's own id. */
    fun replyNodeId(root: JsonObject?, selfNodeId: String): String {
        val target = (root?.get("target_node_id") as? JsonPrimitive)?.takeIf { it.isString }?.content
        return if (target == CATALOG_NODE_ID) CATALOG_NODE_ID else selfNodeId
    }
}
