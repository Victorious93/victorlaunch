package com.victorious.launch.core.protocol

/**
 * Who may run remote action ops, and whether they need on-device
 * confirmation.
 *
 * The **pinned debug controller** (`ai.droidcommand.app` + debug cert) may
 * ask for `app.launch` / `layout.set` / `panel.open`, but each one waits for
 * an on-device Allow (ask first), unless the user chose **Always allow**
 * (Settings, or the Always allow button on the prompt). Victorious chose
 * ask-first on 2026-12-24 because DroidCommand's debug key is public, so
 * anyone can sign an APK that matches the pin.
 *
 * Every other peer keeps the old defaults: external control OFF,
 * `layout.set` still requires confirmation even if that generic
 * switch is later turned on.
 */
object RemoteActionPolicy {
    val FULL_CONTROL_OPS: Set<String> =
        setOf(Ops.APP_LAUNCH, Ops.LAYOUT_SET, Ops.PANEL_OPEN)

    /** Ops only the pinned controller (DroidCommand AI) or VictorLaunch's own UI may call. */
    val CONTROLLER_ONLY_OPS: Set<String> =
        setOf(Ops.ISLAND_WIPE_TIMER_GET, Ops.ISLAND_WIPE_TIMER_SET, Ops.ISLAND_REMOTE_WIPE_SET, Ops.ISLAND_WIPE,
            Ops.ISLAND_APPS_LIST, Ops.ISLAND_APP_SET, Ops.ISLAND_APP_PERMISSION, Ops.PHONE_WIPE_SET, Ops.PHONE_WIPE,
        )

    fun controllerOnlyRefused(
        op: String,
        callerIsPinnedController: Boolean,
        isLocalUi: Boolean,
    ): Boolean = op in CONTROLLER_ONLY_OPS && !callerIsPinnedController && !isLocalUi

    fun controllerHasFullControl(
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
    ): Boolean = callerIsPinnedController && controllerFullControlEnabled

    fun remoteAllowed(
        op: String,
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
        genericExternalControl: Boolean,
    ): Boolean {
        val descriptor = Ops.descriptor(op) ?: return false
        if (op in FULL_CONTROL_OPS) {
            // The pinned controller may always ask; requiresConfirm decides whether it waits for an Allow.
            if (callerIsPinnedController) return true
            return genericExternalControl
        }
        return descriptor.remoteAllowed
    }

    fun requiresConfirm(
        op: String,
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
    ): Boolean {
        val descriptor = Ops.descriptor(op) ?: return true
        if (op in FULL_CONTROL_OPS && callerIsPinnedController) {
            // Ask first unless the user chose Always allow.
            return !controllerFullControlEnabled
        }
        return descriptor.requiresConfirm
    }

    fun allowsAction(
        op: String,
        callerIsPinnedController: Boolean,
        controllerFullControlEnabled: Boolean,
        genericExternalControl: Boolean,
        isLocalUi: Boolean,
    ): Boolean {
        if (op !in FULL_CONTROL_OPS) return true
        if (isLocalUi) return true
        return remoteAllowed(
            op,
            callerIsPinnedController,
            controllerFullControlEnabled,
            genericExternalControl,
        )
    }
}
