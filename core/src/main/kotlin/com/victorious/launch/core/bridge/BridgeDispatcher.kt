package com.victorious.launch.core.bridge

import com.victorious.launch.core.backup.BackupConflictPolicy
import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ForbiddenBackupContentException
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.protocol.ControllerWire
import com.victorious.launch.core.protocol.BridgeResponse
import com.victorious.launch.core.protocol.Envelope
import com.victorious.launch.core.protocol.EnvelopeCodec
import com.victorious.launch.core.protocol.ErrorCategory
import com.victorious.launch.core.protocol.OpKind
import com.victorious.launch.core.protocol.Ops
import com.victorious.launch.core.protocol.Protocol
import com.victorious.launch.core.protocol.RemoteActionPolicy
import com.victorious.launch.core.protocol.ReplayCheck
import com.victorious.launch.core.protocol.ReplayGuard
import com.victorious.launch.core.status.NodeStatusSnapshot
import com.victorious.launch.core.status.NodeStatusSnapshotCodec
import com.victorious.launch.core.status.StatusTrayDomain
import com.victorious.launch.core.status.StatusTrayDomainStatus
import com.victorious.launch.core.status.StatusTrayState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

interface LauncherHost {
    fun nodeId(): String

    fun nowMs(): Long

    fun ownHealth(): NodeStatusSnapshot

    fun preferences(): LauncherPreferences

    fun applyPreferences(prefs: LauncherPreferences)

    fun installedPackages(): List<InstalledApp>

    fun layout(): JsonObject

    /** Apply an already-validated patch; return the new layout (same shape as [layout]). */
    fun setLayout(patch: LayoutPatch): JsonObject

    fun fleetPairs(): List<PairedNode>

    fun runningPackages(): RunningResult

    fun launchApp(packageName: String): Boolean

    fun openPanel(panel: String): Boolean

    fun networkStatus(): JsonObject

    /**
     * The public actions fleet apps offer in their long-press menus (open, compose, VPN on/off…),
     * for installed fleet apps that aren't locked. Read only: nothing here runs an action.
     */
    fun fleetActions(): List<com.victorious.launch.core.fleet.FleetPublicAction> = emptyList()

    /** Open one fleet action after the user allowed it on the phone. False if it couldn't start. */
    fun openFleetAction(action: com.victorious.launch.core.fleet.FleetPublicAction): Boolean = false

    /** The Island inactivity wipe as it stands. A host without it reports `available: false`. */
    fun islandWipeTimer(): JsonObject = buildJsonObject { put("available", false) }

    /**
     * Apply settings the owner allowed on the phone; return the new state (same shape as [islandWipeTimer]).
     * Throws [GateException] when they can't apply, for example with no work profile or no screen lock.
     */
    fun setIslandWipeTimer(settings: com.victorious.launch.core.island.InactivityWipeSettings): JsonObject =
        throw GateException(ErrorCategory.NOT_AVAILABLE, "the inactivity wipe isn't available here")

    /** Turn the remote wipe on or off after the owner allowed it on the phone; return the state from [islandWipeTimer]. */
    fun setIslandRemoteWipe(enabled: Boolean): JsonObject =
        throw GateException(ErrorCategory.NOT_AVAILABLE, "the remote wipe isn't available here")

    /**
     * Start erasing Island for remote wipe [wipeId]. Throws [GateException] with [ErrorCategory.CAPABILITY_OFF] while the
     * remote wipe is off. Asking again with any id while a wipe is under way starts nothing new.
     */
    fun wipeIslandRemotely(wipeId: String): JsonObject =
        throw GateException(ErrorCategory.NOT_AVAILABLE, "the remote wipe isn't available here")

    /** Turn the rooted whole-phone wipe on or off after the owner allowed it; return the state from [islandWipeTimer]. */
    fun setPhoneWipe(settings: com.victorious.launch.core.island.PhoneWipeSettings): JsonObject =
        throw GateException(ErrorCategory.NOT_AVAILABLE, "the whole-phone wipe isn't available here")

    /** Factory-reset the phone for remote wipe [wipeId]; [ErrorCategory.CAPABILITY_OFF] while the whole-phone wipe is off. */
    fun wipePhoneRemotely(wipeId: String): JsonObject =
        throw GateException(ErrorCategory.NOT_AVAILABLE, "the whole-phone wipe isn't available here")

    /** The apps inside Island this launcher can see. A host without Island reports `available: false`. */
    fun islandApps(): JsonObject = buildJsonObject { put("available", false) }

    /** Hand one checked, owner-allowed Island app change to the work-profile copy. */
    fun changeIslandApp(change: com.victorious.launch.core.island.IslandAppChange): JsonObject =
        throw GateException(ErrorCategory.NOT_AVAILABLE, "Island app control isn't available here")
}

data class InstalledApp(val packageName: String, val label: String, val userSerial: Long)

data class PairedNode(val packageName: String, val certSha256: String)

sealed class RunningResult {
    data class Ok(val packages: List<String>) : RunningResult()

    data class Unavailable(val reason: String) : RunningResult()
}

class BridgeDispatcher(
    private val host: LauncherHost,
    private val replayGuard: ReplayGuard = ReplayGuard(clock = { host.nowMs() }),
    val audit: ActionAuditLog = ActionAuditLog(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val wipeIdPattern = Regex("^[A-Za-z0-9-]{8,64}$")

    fun handle(
        raw: String?,
        sourceNodeRef: String,
        callerPaired: Boolean,
        externalControlEnabled: Boolean,
        confirmed: Boolean = false,
        callerIsPinnedController: Boolean = false,
        controllerFullControlEnabled: Boolean = true,
    ): BridgeResponse =
        when (
            val o =
                evaluate(
                    raw, sourceNodeRef, callerPaired, externalControlEnabled, confirmed,
                    callerIsPinnedController, controllerFullControlEnabled,
                )
        ) {
            is Outcome.Done -> o.response
            is Outcome.NeedsConfirm -> o.pending.denialResponse()
        }

    /** Result of [evaluate]: either a final response or an op parked for on-device confirmation. */
    sealed class Outcome {
        data class Done(val response: BridgeResponse) : Outcome()

        data class NeedsConfirm(val pending: PendingConfirm) : Outcome()
    }

    /**
     * An authorized, replay-checked request that only lacks the user's on-device OK.
     * The nonce is already consumed, so it can only be completed once via [complete].
     */
    class PendingConfirm internal constructor(
        val envelope: Envelope,
        val sourceNodeRef: String,
        internal val externalControlEnabled: Boolean,
        internal val callerIsPinnedController: Boolean,
        internal val controllerFullControlEnabled: Boolean,
        /** Plain words for the prompt, when the dispatcher knows more than the raw params. */
        val summary: String? = null,
    ) {
        /** True when the prompt may offer Always allow: the pinned controller asking for an ask-first op. */
        val offersAlwaysAllow: Boolean
            get() = callerIsPinnedController && envelope.op in RemoteActionPolicy.FULL_CONTROL_OPS

        /** Wall-clock ms after which the request may no longer be approved. */
        val expiresAtMs: Long
            get() = envelope.timestampMs + (if (envelope.ttlMs <= 0) Protocol.DEFAULT_TTL_MS else Protocol.clampTtl(envelope.ttlMs))

        internal var done = false

        fun denialResponse(): BridgeResponse =
            BridgeResponse.fail(
                envelope.requestId,
                ErrorCategory.CONFIRMATION_REQUIRED,
                "${envelope.op} needs on-device confirmation",
            )
    }

    /**
     * Finish a parked request. Approved and still inside its ttl -> run it.
     * Denied -> confirmation_required. Ttl elapsed -> expired. Second call -> replay_detected.
     */
    @Synchronized
    fun complete(pending: PendingConfirm, approved: Boolean): BridgeResponse {
        val env = pending.envelope
        if (pending.done) {
            return BridgeResponse.fail(env.requestId, ErrorCategory.REPLAY_DETECTED, "already completed")
        }
        pending.done = true
        if (host.nowMs() > pending.expiresAtMs) {
            return finish(env, pending.sourceNodeRef, BridgeResponse.fail(env.requestId, ErrorCategory.EXPIRED, "confirmation window elapsed"))
        }
        if (!approved) {
            return finish(env, pending.sourceNodeRef, BridgeResponse.fail(env.requestId, ErrorCategory.CONFIRMATION_REQUIRED, "declined on device"))
        }
        return run(
            env, pending.sourceNodeRef, pending.externalControlEnabled, false,
            pending.callerIsPinnedController, pending.controllerFullControlEnabled,
        )
    }

    fun evaluate(
        raw: String?,
        sourceNodeRef: String,
        callerPaired: Boolean,
        externalControlEnabled: Boolean,
        confirmed: Boolean = false,
        callerIsPinnedController: Boolean = false,
        controllerFullControlEnabled: Boolean = true,
    ): Outcome {
        val r = evaluateInner(
            raw, sourceNodeRef, callerPaired, externalControlEnabled, confirmed,
            callerIsPinnedController, controllerFullControlEnabled,
        )
        return if (r is BridgeResponse) Outcome.Done(r) else r as Outcome
    }

    private fun evaluateInner(
        raw: String?,
        sourceNodeRef: String,
        callerPaired: Boolean,
        externalControlEnabled: Boolean,
        confirmed: Boolean,
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
    ): Any {
        if (raw.isNullOrBlank()) {
            return BridgeResponse.fail(null, ErrorCategory.INVALID_PARAMETERS, "empty request")
        }
        val root =
            try {
                json.parseToJsonElement(raw).jsonObject
            } catch (e: Exception) {
                return BridgeResponse.fail(null, ErrorCategory.INVALID_PARAMETERS, "not json")
            }
        val env =
            try {
                EnvelopeCodec.parse(root).let {
                    if (it.controllerPlain) {
                        it.copy(nonce = ControllerWire.nonceFor(it.requestId), timestampMs = host.nowMs())
                    } else {
                        it
                    }
                }
            } catch (e: Exception) {
                return BridgeResponse.fail(null, ErrorCategory.INVALID_PARAMETERS, "invalid envelope")
            }
        if (env.op.isBlank() || env.requestId.isBlank() || env.nonce.isBlank()) {
            return BridgeResponse.fail(
                env.requestId.ifBlank { null },
                ErrorCategory.INVALID_PARAMETERS,
                "op, requestId and nonce are required",
            )
        }
        if (env.targetNodeRef.isBlank()) {
            return BridgeResponse.fail(env.requestId, ErrorCategory.INVALID_PARAMETERS, "targetNodeRef is blank")
        }
        val self = host.nodeId()
        if (env.targetNodeRef != self &&
            env.targetNodeRef != "controller" &&
            env.targetNodeRef != Protocol.PACKAGE_NAME &&
            !ControllerWire.acceptsTarget(env)
        ) {
            return BridgeResponse.fail(env.requestId, ErrorCategory.NOT_FOUND, "unknown targetNodeRef")
        }
        if (!callerPaired) {
            return finish(
                env,
                sourceNodeRef,
                BridgeResponse.fail(env.requestId, ErrorCategory.NOT_PAIRED, "caller is not paired"),
            )
        }
        when (val replay = replayGuard.check(sourceNodeRef, env.nonce, env.timestampMs, env.ttlMs)) {
            ReplayCheck.Ok -> Unit
            is ReplayCheck.Rejected ->
                return finish(
                    env,
                    sourceNodeRef,
                    BridgeResponse.fail(env.requestId, replay.category, replay.message),
                )
        }
        val descriptor = Ops.descriptor(env.op)
        if (descriptor == null) {
            return BridgeResponse.fail(env.requestId, ErrorCategory.UNSUPPORTED_OP, "unsupported op ${env.op}")
        }
        val isLocalUi = sourceNodeRef == self || sourceNodeRef == Protocol.PACKAGE_NAME
        if (RemoteActionPolicy.controllerOnlyRefused(env.op, callerIsPinnedController, isLocalUi)) {
            return finish(
                env,
                sourceNodeRef,
                BridgeResponse.fail(env.requestId, ErrorCategory.UNAUTHORIZED, "only DroidCommand AI may use ${env.op}"),
            )
        }
        // Fleet Orchestrator contract: read ops answer directly for any paired
        // (package+cert-verified) caller. Only actions need the generic external-control
        // switch, except for droidcommand-AI (pinned package+cert) and our own UI.
        if (descriptor.kind == OpKind.ACTION && !isLocalUi && !callerIsPinnedController && !externalControlEnabled) {
            return finish(
                env,
                sourceNodeRef,
                BridgeResponse.fail(env.requestId, ErrorCategory.EXTERNAL_CONTROL_DISABLED, "external control is off"),
            )
        }
        if (
            !RemoteActionPolicy.allowsAction(
                env.op,
                callerIsPinnedController,
                controllerFullControlEnabled,
                externalControlEnabled,
                isLocalUi,
            )
        ) {
            return finish(
                env,
                sourceNodeRef,
                BridgeResponse.fail(
                    env.requestId,
                    ErrorCategory.EXTERNAL_CONTROL_DISABLED,
                    "external control is off",
                ),
            )
        }
        if (
            !isLocalUi &&
            !RemoteActionPolicy.remoteAllowed(
                env.op,
                callerIsPinnedController,
                controllerFullControlEnabled,
                externalControlEnabled,
            )
        ) {
            return finish(
                env,
                sourceNodeRef,
                BridgeResponse.fail(
                    env.requestId,
                    ErrorCategory.CAPABILITY_OFF,
                    "${env.op} is not remoteAllowed",
                ),
            )
        }
        if (
            RemoteActionPolicy.requiresConfirm(
                env.op,
                callerIsPinnedController,
                controllerFullControlEnabled,
            ) &&
            !env.dryRun &&
            !confirmed
        ) {
            if (env.op == Ops.FLEET_ACTION_OPEN && !isLocalUi) {
                // Only the pinned controller, or any peer when the generic external-control switch
                // is on, may ask. It always waits for the on-device Allow.
                if (!callerIsPinnedController && !externalControlEnabled) {
                    return finish(
                        env,
                        sourceNodeRef,
                        BridgeResponse.fail(env.requestId, ErrorCategory.EXTERNAL_CONTROL_DISABLED, "external control is off"),
                    )
                }
                // Check it's a real, openable action before bothering the user with a prompt.
                val action =
                    try {
                        resolveFleetAction(env)
                    } catch (e: GateException) {
                        return finish(env, sourceNodeRef, BridgeResponse.fail(env.requestId, e.category, e.message ?: e.category))
                    }
                audit.record(
                    ActionAuditEvent(host.nowMs(), sourceNodeRef, env.op, env.requestId, env.nonce, false, "awaiting_confirm"),
                )
                return Outcome.NeedsConfirm(
                    PendingConfirm(
                        env, sourceNodeRef, externalControlEnabled, callerIsPinnedController, controllerFullControlEnabled,
                        summary = "Open \u201c${action.label}\u201d in ${action.packageName}",
                    ),
                )
            }
            if (env.op == Ops.ISLAND_WIPE_TIMER_SET && !isLocalUi) {
                // Validate before bothering the user with a prompt.
                val settings =
                    try {
                        wipeTimerSettings(env)
                    } catch (e: GateException) {
                        return finish(env, sourceNodeRef, BridgeResponse.fail(env.requestId, e.category, e.message ?: e.category))
                    }
                audit.record(
                    ActionAuditEvent(host.nowMs(), sourceNodeRef, env.op, env.requestId, env.nonce, false, "awaiting_confirm"),
                )
                val hours = settings.timeoutMs / com.victorious.launch.core.island.InactivityWipeSettings.HOUR_MS
                return Outcome.NeedsConfirm(
                    PendingConfirm(
                        env, sourceNodeRef, externalControlEnabled, callerIsPinnedController, controllerFullControlEnabled,
                        summary =
                            if (settings.enabled) {
                                "Turn on the Island inactivity wipe: if this phone isn't unlocked for $hours hours, " +
                                    "every app and file in Island is erased. Your personal apps are not touched."
                            } else {
                                "Turn off the Island inactivity wipe."
                            },
                    ),
                )
            }
            if (env.op == Ops.ISLAND_REMOTE_WIPE_SET && !isLocalUi) {
                val enabled =
                    try {
                        remoteWipeEnabledParam(env)
                    } catch (e: GateException) {
                        return finish(env, sourceNodeRef, BridgeResponse.fail(env.requestId, e.category, e.message ?: e.category))
                    }
                audit.record(
                    ActionAuditEvent(host.nowMs(), sourceNodeRef, env.op, env.requestId, env.nonce, false, "awaiting_confirm"),
                )
                return Outcome.NeedsConfirm(
                    PendingConfirm(
                        env, sourceNodeRef, externalControlEnabled, callerIsPinnedController, controllerFullControlEnabled,
                        summary =
                            if (enabled) {
                                "Turn on the Island remote wipe: DroidCommand AI may then erase every app and file in Island " +
                                    "without asking on this phone, when it receives a remote wipe you sent from your paired " +
                                    "VictorLinux coordinator. Your personal apps are not touched."
                            } else {
                                "Turn off the Island remote wipe."
                            },
                    ),
                )
            }
            if (env.op == Ops.PHONE_WIPE_SET && !isLocalUi) {
                val settings =
                    try {
                        phoneWipeSettings(env)
                    } catch (e: GateException) {
                        return finish(env, sourceNodeRef, BridgeResponse.fail(env.requestId, e.category, e.message ?: e.category))
                    }
                audit.record(
                    ActionAuditEvent(host.nowMs(), sourceNodeRef, env.op, env.requestId, env.nonce, false, "awaiting_confirm"),
                )
                return Outcome.NeedsConfirm(
                    PendingConfirm(
                        env, sourceNodeRef, externalControlEnabled, callerIsPinnedController, controllerFullControlEnabled,
                        summary = com.victorious.launch.core.island.PhoneWipe.summary(settings),
                    ),
                )
            }
            if ((env.op == Ops.ISLAND_APP_SET || env.op == Ops.ISLAND_APP_PERMISSION) && !isLocalUi) {
                val change =
                    try {
                        islandAppChange(env)
                    } catch (e: GateException) {
                        return finish(env, sourceNodeRef, BridgeResponse.fail(env.requestId, e.category, e.message ?: e.category))
                    }
                audit.record(
                    ActionAuditEvent(host.nowMs(), sourceNodeRef, env.op, env.requestId, env.nonce, false, "awaiting_confirm"),
                )
                return Outcome.NeedsConfirm(
                    PendingConfirm(
                        env, sourceNodeRef, externalControlEnabled, callerIsPinnedController, controllerFullControlEnabled,
                        summary = change.summary(),
                    ),
                )
            }
            if ((env.op == Ops.APP_LAUNCH || env.op == Ops.PANEL_OPEN) && !isLocalUi) {
                // Validate before bothering the user with a prompt.
                val summary =
                    try {
                        launchOrPanelSummary(env)
                    } catch (e: GateException) {
                        return finish(env, sourceNodeRef, BridgeResponse.fail(env.requestId, e.category, e.message ?: e.category))
                    }
                audit.record(
                    ActionAuditEvent(host.nowMs(), sourceNodeRef, env.op, env.requestId, env.nonce, false, "awaiting_confirm"),
                )
                return Outcome.NeedsConfirm(
                    PendingConfirm(
                        env, sourceNodeRef, externalControlEnabled, callerIsPinnedController, controllerFullControlEnabled,
                        summary = summary,
                    ),
                )
            }
            if (env.op == Ops.LAYOUT_SET && !isLocalUi) {
                // Validate before bothering the user with a prompt.
                try {
                    LayoutPatch.parse(env.params)
                } catch (e: GateException) {
                    return finish(env, sourceNodeRef, BridgeResponse.fail(env.requestId, e.category, e.message ?: e.category))
                }
                audit.record(
                    ActionAuditEvent(host.nowMs(), sourceNodeRef, env.op, env.requestId, env.nonce, false, "awaiting_confirm"),
                )
                return Outcome.NeedsConfirm(
                    PendingConfirm(env, sourceNodeRef, externalControlEnabled, callerIsPinnedController, controllerFullControlEnabled),
                )
            }
            return finish(
                env,
                sourceNodeRef,
                BridgeResponse.fail(
                    env.requestId,
                    ErrorCategory.CONFIRMATION_REQUIRED,
                    "${env.op} needs on-device confirmation",
                ),
            )
        }
        return run(env, sourceNodeRef, externalControlEnabled, isLocalUi, callerIsPinnedController, controllerFullControlEnabled)
    }

    private fun run(
        env: Envelope,
        sourceNodeRef: String,
        externalControlEnabled: Boolean,
        isLocalUi: Boolean,
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
    ): BridgeResponse {
        return try {
            finish(
                env,
                sourceNodeRef,
                dispatch(
                    env,
                    externalControlEnabled,
                    isLocalUi,
                    callerIsPinnedController,
                    controllerFullControlEnabled,
                ),
            )
        } catch (e: GateException) {
            finish(env, sourceNodeRef, BridgeResponse.fail(env.requestId, e.category, e.message ?: e.category))
        } catch (e: ForbiddenBackupContentException) {
            finish(
                env,
                sourceNodeRef,
                BridgeResponse.fail(env.requestId, ErrorCategory.INVALID_PARAMETERS, e.message ?: "forbidden"),
            )
        } catch (e: Exception) {
            finish(
                env,
                sourceNodeRef,
                BridgeResponse.fail(env.requestId, ErrorCategory.INTERNAL, e.message ?: "internal"),
            )
        }
    }

    private fun finish(env: Envelope, sourceNodeRef: String, resp: BridgeResponse): BridgeResponse {
        maybeAudit(env, sourceNodeRef, resp)
        return resp
    }

    private fun maybeAudit(env: Envelope, sourceNodeRef: String, resp: BridgeResponse) {
        val kind = Ops.descriptor(env.op)?.kind ?: return
        if (kind != OpKind.ACTION && kind != OpKind.DESTRUCTIVE) return
        audit.record(
            ActionAuditEvent(
                atMs = host.nowMs(),
                sourceNodeRef = sourceNodeRef,
                op = env.op,
                requestId = env.requestId,
                nonce = env.nonce,
                ok = resp.ok,
                detail = resp.error?.category ?: "ok",
            ),
        )
    }

    private fun dispatch(
        env: Envelope,
        externalControlEnabled: Boolean,
        isLocalUi: Boolean,
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
    ): BridgeResponse {
        val result =
            when (env.op) {
                Ops.CAPABILITIES_GET ->
                    capabilities(
                        callerIsPinnedController,
                        controllerFullControlEnabled,
                        externalControlEnabled,
                    )
                Ops.NODE_STATUS_GET -> NodeStatusSnapshotCodec.encode(host.ownHealth())
                Ops.NETWORK_STATUS -> host.networkStatus()
                Ops.FLEET_LIST -> fleet()
                Ops.FLEET_ACTIONS_LIST -> fleetActions()
                Ops.LAYOUT_GET -> host.layout()
                Ops.INSTALLED_LIST -> installed()
                Ops.RUNNING_LIST -> return runningResponse(env.requestId)
                Ops.CONFIG_EXPORT -> configExport()
                Ops.CONFIG_IMPORT -> configImport(env, isLocalUi)
                Ops.APP_LAUNCH ->
                    appLaunch(env, callerIsPinnedController, controllerFullControlEnabled, externalControlEnabled, isLocalUi)
                Ops.LAYOUT_SET ->
                    layoutSet(env, callerIsPinnedController, controllerFullControlEnabled, externalControlEnabled, isLocalUi)
                Ops.PANEL_OPEN ->
                    panelOpen(env, callerIsPinnedController, controllerFullControlEnabled, externalControlEnabled, isLocalUi)
                Ops.FLEET_ACTION_OPEN -> fleetActionOpen(env)
                Ops.ISLAND_WIPE_TIMER_GET -> host.islandWipeTimer()
                Ops.ISLAND_WIPE_TIMER_SET -> wipeTimerSet(env)
                Ops.ISLAND_REMOTE_WIPE_SET -> remoteWipeSet(env)
                Ops.ISLAND_WIPE -> islandWipe(env)
                Ops.PHONE_WIPE_SET -> phoneWipeSet(env)
                Ops.PHONE_WIPE -> phoneWipe(env)
                Ops.ISLAND_APPS_LIST -> host.islandApps()
                Ops.ISLAND_APP_SET, Ops.ISLAND_APP_PERMISSION -> islandAppRun(env)
                else -> return BridgeResponse.fail(env.requestId, ErrorCategory.UNSUPPORTED_OP, env.op)
            }
        return BridgeResponse.ok(env.requestId, result)
    }

    private fun capabilities(
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
        genericExternalControl: Boolean,
    ): JsonObject =
        buildJsonObject {
            put("protocolMajor", Protocol.PROTOCOL_MAJOR)
            put("protocolMinor", Protocol.PROTOCOL_MINOR)
            put("externalControlEnabled", genericExternalControl)
            put("controllerFullControl", RemoteActionPolicy.controllerHasFullControl(callerIsPinnedController, controllerFullControlEnabled))
            putJsonArray("panels") { Panels.ALL.forEach { add(JsonPrimitive(it)) } }
            putJsonArray("ops") {
                Ops.ALL.forEach { op ->
                    add(
                        buildJsonObject {
                            put("name", op.name)
                            put("kind", op.kind.wire)
                            put(
                                "remoteAllowed",
                                RemoteActionPolicy.remoteAllowed(
                                    op.name,
                                    callerIsPinnedController,
                                    controllerFullControlEnabled,
                                    genericExternalControl,
                                ),
                            )
                            put(
                                "requiresConfirm",
                                RemoteActionPolicy.requiresConfirm(
                                    op.name,
                                    callerIsPinnedController,
                                    controllerFullControlEnabled,
                                ),
                            )
                        },
                    )
                }
            }
        }

    private fun fleet(): JsonObject =
        buildJsonObject {
            putJsonArray("nodes") {
                host.fleetPairs().forEach { n ->
                    add(
                        buildJsonObject {
                            put("packageName", n.packageName)
                            put("certSha256", n.certSha256)
                        },
                    )
                }
            }
        }

    private fun fleetActions(): JsonObject {
        val locked = host.preferences().lockedPackages.toSet()
        return buildJsonObject {
            putJsonArray("actions") {
                host.fleetActions().filterNot { it.packageName in locked }.forEach { a ->
                    add(
                        buildJsonObject {
                            put("packageName", a.packageName)
                            put("id", a.id)
                            put("label", a.label)
                            put("kind", a.kind.name.lowercase())
                        },
                    )
                }
            }
        }
    }

    /**
     * The listed action named by `packageName` + `id`, looked up again on every call so a lock or
     * uninstall since the list was read still counts. VPN switches are never opened this way.
     */
    private fun resolveFleetAction(env: Envelope): com.victorious.launch.core.fleet.FleetPublicAction {
        fun param(k: String) =
            (env.params[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: throw GateException(ErrorCategory.INVALID_PARAMETERS, "$k is required")
        val pkg = param("packageName")
        val id = param("id")
        if (pkg in host.preferences().lockedPackages) {
            throw GateException(ErrorCategory.PERMISSION, "app is locked on this phone")
        }
        val action =
            host.fleetActions().firstOrNull { it.packageName == pkg && it.id == id }
                ?: throw GateException(ErrorCategory.NOT_FOUND, "no such fleet action")
        if (com.victorious.launch.core.fleet.FleetVpnToggles.isToggle(action)) {
            throw GateException(ErrorCategory.PERMISSION, "VPN switches can't be opened over the bridge")
        }
        return action
    }

    /** `enabled` (true or false) and optional `timeout_hours` (2 to 720, default 72). */
    private fun wipeTimerSettings(env: Envelope): com.victorious.launch.core.island.InactivityWipeSettings {
        val extra = env.params.keys - setOf("enabled", "timeout_hours")
        if (extra.isNotEmpty()) throw GateException(ErrorCategory.INVALID_PARAMETERS, "unknown parameter ${extra.first()}")
        val enabled = (env.params["enabled"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()
        val hoursRaw = env.params["timeout_hours"]
        val hours: Any? =
            when {
                hoursRaw == null -> null
                hoursRaw is JsonPrimitive && !hoursRaw.isString -> hoursRaw.content.toLongOrNull() ?: hoursRaw.content
                else -> hoursRaw.toString()
            }
        return com.victorious.launch.core.island.InactivityWipe.parseSettings(enabled, hours).getOrElse {
            throw GateException(ErrorCategory.INVALID_PARAMETERS, it.message ?: "invalid settings")
        }
    }

    private fun wipeTimerSet(env: Envelope): JsonObject {
        val settings = wipeTimerSettings(env)
        if (env.dryRun) {
            return buildJsonObject {
                put("dryRun", true)
                put("enabled", settings.enabled)
                put("timeout_hours", settings.timeoutMs / com.victorious.launch.core.island.InactivityWipeSettings.HOUR_MS)
            }
        }
        return host.setIslandWipeTimer(settings)
    }

    /** `enabled`, a JSON true or false, and nothing else. */
    private fun remoteWipeEnabledParam(env: Envelope): Boolean {
        val extra = env.params.keys - setOf("enabled")
        if (extra.isNotEmpty()) throw GateException(ErrorCategory.INVALID_PARAMETERS, "unknown parameter ${extra.first()}")
        return (env.params["enabled"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()
            ?: throw GateException(ErrorCategory.INVALID_PARAMETERS, "enabled must be true or false")
    }

    private fun remoteWipeSet(env: Envelope): JsonObject {
        val enabled = remoteWipeEnabledParam(env)
        if (env.dryRun) {
            return buildJsonObject {
                put("dryRun", true)
                put("remote_wipe_enabled", enabled)
            }
        }
        return host.setIslandRemoteWipe(enabled)
    }

    /** `wipe_id` (8 to 64 letters, digits or `-`) and nothing else; the request itself must say `destructive: true`. */
    private fun islandWipe(env: Envelope): JsonObject {
        val extra = env.params.keys - setOf("wipe_id")
        if (extra.isNotEmpty()) throw GateException(ErrorCategory.INVALID_PARAMETERS, "unknown parameter ${extra.first()}")
        val id = (env.params["wipe_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (id == null || !wipeIdPattern.matches(id)) {
            throw GateException(ErrorCategory.INVALID_PARAMETERS, "wipe_id must be 8 to 64 letters, digits or -")
        }
        if (!env.destructive) throw GateException(ErrorCategory.INVALID_PARAMETERS, "island.wipe needs destructive: true")
        if (env.dryRun) {
            return buildJsonObject {
                put("dryRun", true)
                put("wipe_id", id)
            }
        }
        return host.wipeIslandRemotely(id)
    }

    /** `enabled` and optional `timer`, JSON booleans, nothing else. */
    private fun phoneWipeSettings(env: Envelope): com.victorious.launch.core.island.PhoneWipeSettings {
        fun bool(k: String) = (env.params[k] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()
        if (env.params.containsKey("timer") && bool("timer") == null) {
            throw GateException(ErrorCategory.INVALID_PARAMETERS, "timer must be true or false")
        }
        return com.victorious.launch.core.island.PhoneWipe.parseSettings(bool("enabled"), bool("timer"), env.params.keys - setOf("enabled", "timer"))
            .getOrElse { throw GateException(ErrorCategory.INVALID_PARAMETERS, it.message ?: "invalid settings") }
    }

    private fun phoneWipeSet(env: Envelope): JsonObject {
        val settings = phoneWipeSettings(env)
        if (env.dryRun) {
            return buildJsonObject {
                put("dryRun", true)
                put("phone_wipe_enabled", settings.enabled)
                put("phone_wipe_on_timer", settings.onTimer)
            }
        }
        return host.setPhoneWipe(settings)
    }

    /** Same shape as [islandWipe]: `wipe_id` only, and `destructive: true` on the request. */
    private fun phoneWipe(env: Envelope): JsonObject {
        val extra = env.params.keys - setOf("wipe_id")
        if (extra.isNotEmpty()) throw GateException(ErrorCategory.INVALID_PARAMETERS, "unknown parameter ${extra.first()}")
        val id = (env.params["wipe_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (id == null || !wipeIdPattern.matches(id)) {
            throw GateException(ErrorCategory.INVALID_PARAMETERS, "wipe_id must be 8 to 64 letters, digits or -")
        }
        if (!env.destructive) throw GateException(ErrorCategory.INVALID_PARAMETERS, "phone.wipe needs destructive: true")
        if (env.dryRun) {
            return buildJsonObject {
                put("dryRun", true)
                put("wipe_id", id)
            }
        }
        return host.wipePhoneRemotely(id)
    }

    /** String-only params for the Island app ops; anything else is refused before a prompt. */
    private fun islandAppChange(env: Envelope): com.victorious.launch.core.island.IslandAppChange {
        val params =
            env.params.mapValues { (k, v) ->
                (v as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?: throw GateException(ErrorCategory.INVALID_PARAMETERS, "$k must be a string")
            }
        val parsed =
            if (env.op == Ops.ISLAND_APP_SET) {
                com.victorious.launch.core.island.IslandAppControl.appSet(params)
            } else {
                com.victorious.launch.core.island.IslandAppControl.permission(params)
            }
        return parsed.getOrElse { throw GateException(ErrorCategory.INVALID_PARAMETERS, it.message ?: "invalid") }
    }

    private fun islandAppRun(env: Envelope): JsonObject {
        val change = islandAppChange(env)
        if (env.dryRun) {
            return buildJsonObject {
                put("dryRun", true)
                put("package", change.packageName)
                put("command", change.command.wire)
            }
        }
        return host.changeIslandApp(change)
    }

    private fun fleetActionOpen(env: Envelope): JsonObject {
        val action = resolveFleetAction(env)
        if (env.dryRun) {
            return buildJsonObject {
                put("dryRun", true)
                put("packageName", action.packageName)
                put("id", action.id)
                put("label", action.label)
            }
        }
        if (!host.openFleetAction(action)) throw GateException(ErrorCategory.NOT_FOUND, "action couldn't start")
        return buildJsonObject {
            put("opened", action.id)
            put("packageName", action.packageName)
        }
    }

    private fun installed(): JsonObject =
        buildJsonObject {
            putJsonArray("apps") {
                host.installedPackages().forEach { app ->
                    add(
                        buildJsonObject {
                            put("packageName", app.packageName)
                            put("label", app.label)
                            put("userSerial", app.userSerial)
                        },
                    )
                }
            }
        }

    private fun runningResponse(requestId: String): BridgeResponse {
        return when (val r = host.runningPackages()) {
            is RunningResult.Ok ->
                BridgeResponse.ok(
                    requestId,
                    buildJsonObject {
                        putJsonArray("packages") { r.packages.forEach { add(JsonPrimitive(it)) } }
                    },
                )
            is RunningResult.Unavailable ->
                BridgeResponse.fail(requestId, r.reason, "usage access is not granted")
        }
    }

    private fun configExport(): JsonObject {
        val text = ConfigBackupCodec.exportJson(host.preferences())
        return buildJsonObject {
            put("packageName", Protocol.PACKAGE_NAME)
            put("schemaVersion", LauncherPreferences.SCHEMA_VERSION)
            put("clearPayload", text)
            put("wrapping", "none")
        }
    }

    private fun configImport(env: Envelope, isLocalUi: Boolean): JsonObject {
        val bundle = env.params["bundle"]?.jsonPrimitive?.contentOrNull
            ?: env.params["clearPayload"]?.jsonPrimitive?.contentOrNull
            ?: throw ForbiddenBackupContentException("bundle is required")
        val policy = BackupConflictPolicy.fromWire(env.params["conflictPolicy"]?.jsonPrimitive?.contentOrNull)
        val report =
            ConfigBackupCodec.import(
                live = host.preferences(),
                incomingJson = bundle,
                dryRun = env.dryRun,
                policy = policy,
                confirmed = isLocalUi || !env.dryRun,
            )
        if (!env.dryRun && report.applied) {
            val prefs = report.preferences ?: host.preferences()
            host.applyPreferences(prefs.copy(externalControlEnabled = false))
        }
        return buildJsonObject {
            put("dryRun", report.dryRun)
            put("applied", report.applied)
            putJsonArray("notes") { report.notes.forEach { add(JsonPrimitive(it)) } }
        }
    }

    private fun appLaunch(
        env: Envelope,
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
        genericExternalControl: Boolean,
        isLocalUi: Boolean,
    ): JsonObject {
        if (
            !RemoteActionPolicy.allowsAction(
                Ops.APP_LAUNCH,
                callerIsPinnedController,
                controllerFullControlEnabled,
                genericExternalControl,
                isLocalUi,
            )
        ) {
            throw GateException(ErrorCategory.EXTERNAL_CONTROL_DISABLED, "external control is off")
        }
        val pkg = (env.params["packageName"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: throw GateException(ErrorCategory.INVALID_PARAMETERS, "packageName is required")
        // A locked app (Settings > Lockdown) only opens after biometrics on the phone, which a
        // remote launch can't give, so the controller is told no instead.
        if (pkg in host.preferences().lockedPackages) {
            throw GateException(ErrorCategory.PERMISSION, "app is locked on this phone")
        }
        val ok = host.launchApp(pkg)
        if (!ok) throw GateException(ErrorCategory.NOT_FOUND, "app not found")
        return buildJsonObject { put("launched", pkg) }
    }

    /** Plain words for the ask-first prompt; throws the same errors the op itself would. */
    private fun launchOrPanelSummary(env: Envelope): String =
        if (env.op == Ops.APP_LAUNCH) {
            val pkg = (env.params["packageName"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?: throw GateException(ErrorCategory.INVALID_PARAMETERS, "packageName is required")
            if (pkg in host.preferences().lockedPackages) {
                throw GateException(ErrorCategory.PERMISSION, "app is locked on this phone")
            }
            "Open the app $pkg"
        } else {
            val panel = (env.params["panel"] as? JsonPrimitive)?.contentOrNull ?: "drawer"
            if (!Panels.isKnown(panel)) throw GateException(ErrorCategory.NOT_FOUND, "unknown panel")
            "Open the $panel panel"
        }

    private fun layoutSet(
        env: Envelope,
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
        genericExternalControl: Boolean,
        isLocalUi: Boolean,
    ): JsonObject {
        if (
            !RemoteActionPolicy.allowsAction(
                Ops.LAYOUT_SET,
                callerIsPinnedController,
                controllerFullControlEnabled,
                genericExternalControl,
                isLocalUi,
            )
        ) {
            throw GateException(ErrorCategory.EXTERNAL_CONTROL_DISABLED, "external control is off")
        }
        return host.setLayout(LayoutPatch.parse(env.params))
    }

    private fun panelOpen(
        env: Envelope,
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
        genericExternalControl: Boolean,
        isLocalUi: Boolean,
    ): JsonObject {
        if (
            !RemoteActionPolicy.allowsAction(
                Ops.PANEL_OPEN,
                callerIsPinnedController,
                controllerFullControlEnabled,
                genericExternalControl,
                isLocalUi,
            )
        ) {
            throw GateException(ErrorCategory.EXTERNAL_CONTROL_DISABLED, "external control is off")
        }
        val panel = (env.params["panel"] as? JsonPrimitive)?.contentOrNull ?: "drawer"
        if (!Panels.isKnown(panel)) throw GateException(ErrorCategory.NOT_FOUND, "unknown panel")
        val ok = host.openPanel(panel)
        if (!ok) throw GateException(ErrorCategory.NOT_FOUND, "unknown panel")
        return buildJsonObject { put("panel", panel) }
    }
}

class GateException(val category: String, message: String) : Exception(message)

fun ownNodeHealth(
    nodeId: String,
    nowMs: Long,
    detail: String? = "launcher process alive",
    network: StatusTrayDomainStatus =
        StatusTrayDomainStatus(
            name = StatusTrayDomain.NETWORK,
            state = StatusTrayState.OFF,
            detail = "monitor off",
        ),
): NodeStatusSnapshot =
    NodeStatusSnapshot(
        nodeId = nodeId,
        packageName = Protocol.PACKAGE_NAME,
        connectionClass = Protocol.CONNECTION_EXTERNAL_NODE,
        updatedAtMs = nowMs,
        domains =
            listOf(
                StatusTrayDomainStatus(
                    name = StatusTrayDomain.NODE_HEALTH,
                    state = StatusTrayState.OK,
                    detail = detail,
                ),
                network,
            ),
    )
