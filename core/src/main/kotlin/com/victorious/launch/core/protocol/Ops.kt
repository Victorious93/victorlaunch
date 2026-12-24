package com.victorious.launch.core.protocol

enum class OpKind {
    READ,
    ACTION,
    DESTRUCTIVE,
    ;

    val wire: String
        get() =
            when (this) {
                READ -> "read"
                ACTION -> "action"
                DESTRUCTIVE -> "destructive"
            }
}

data class OpDescriptor(
    val name: String,
    val kind: OpKind,
    val remoteAllowed: Boolean,
    val requiresConfirm: Boolean,
)

object Ops {
    const val CAPABILITIES_GET = "capabilities.get"
    const val NODE_STATUS_GET = "node.status.get"
    const val CONFIG_EXPORT = "config.export"
    const val CONFIG_IMPORT = "config.import"
    const val FLEET_LIST = "fleet.list"
    const val LAYOUT_GET = "layout.get"
    const val LAYOUT_SET = "layout.set"
    const val INSTALLED_LIST = "installed.list"
    const val RUNNING_LIST = "running.list"
    const val APP_LAUNCH = "app.launch"
    const val PANEL_OPEN = "panel.open"
    const val NETWORK_STATUS = "network.status"
    const val FLEET_ACTIONS_LIST = "fleet.actions.list"

    /**
     * Open one action from [FLEET_ACTIONS_LIST]. Every caller, the pinned controller included,
     * waits for Allow on the phone; VPN switches are refused.
     */
    const val FLEET_ACTION_OPEN = "fleet.action.open"

    /** The Island inactivity wipe's settings and countdown. Only DroidCommand AI (pinned package and certificate) may ask. */
    const val ISLAND_WIPE_TIMER_GET = "island.wipe_timer.get"

    /**
     * Turn the Island inactivity wipe on or off, or change its length. Only DroidCommand AI may ask, and every change
     * waits for Allow on the phone, DroidCommand's included.
     */
    const val ISLAND_WIPE_TIMER_SET = "island.wipe_timer.set"

    /**
     * Turn the Island remote wipe on or off. Only DroidCommand AI may ask, and the change waits for Allow on the phone.
     * While it is on, [ISLAND_WIPE] from DroidCommand erases Island without asking, because a lost phone can't answer.
     */
    const val ISLAND_REMOTE_WIPE_SET = "island.remote_wipe.set"

    /**
     * Erase Island now, for a remote wipe DroidCommand AI checked. Only DroidCommand AI may ask, the request must say
     * `destructive: true`, and it is refused unless the owner turned the remote wipe on with [ISLAND_REMOTE_WIPE_SET].
     */
    const val ISLAND_WIPE = "island.wipe"

    /**
     * Turn the rooted whole-phone wipe on or off (`enabled`, optional `timer`). Only DroidCommand AI may ask, the change
     * waits for Allow on the phone, and turning it on needs root (Dev panel → Allow root, and `su` granting uid 0).
     */
    const val PHONE_WIPE_SET = "phone.wipe.set"

    /**
     * Factory-reset the whole phone now, for a remote wipe DroidCommand AI checked. Only DroidCommand AI may ask, the
     * request must say `destructive: true`, and it is refused unless the owner turned the whole-phone wipe on.
     */
    const val PHONE_WIPE = "phone.wipe"

    /** The apps inside Island that the launcher can see. Only DroidCommand AI may ask. */
    const val ISLAND_APPS_LIST = "island.apps.list"

    /** Freeze, unfreeze, hide or unhide one Island app. Only DroidCommand AI may ask; every change waits for Allow. */
    const val ISLAND_APP_SET = "island.app.set"

    /** Grant, deny or reset one runtime permission of an Island app. Only DroidCommand AI may ask; Allow every time. */
    const val ISLAND_APP_PERMISSION = "island.app.permission"

    val ALL: List<OpDescriptor> =
        listOf(
            OpDescriptor(CAPABILITIES_GET, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(NODE_STATUS_GET, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(NETWORK_STATUS, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(FLEET_LIST, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(FLEET_ACTIONS_LIST, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(LAYOUT_GET, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(INSTALLED_LIST, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(RUNNING_LIST, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(CONFIG_EXPORT, OpKind.ACTION, remoteAllowed = false, requiresConfirm = false),
            OpDescriptor(CONFIG_IMPORT, OpKind.ACTION, remoteAllowed = false, requiresConfirm = true),
            OpDescriptor(APP_LAUNCH, OpKind.ACTION, remoteAllowed = false, requiresConfirm = false),
            OpDescriptor(LAYOUT_SET, OpKind.ACTION, remoteAllowed = false, requiresConfirm = true),
            OpDescriptor(PANEL_OPEN, OpKind.ACTION, remoteAllowed = false, requiresConfirm = false),
            OpDescriptor(FLEET_ACTION_OPEN, OpKind.ACTION, remoteAllowed = true, requiresConfirm = true),
            OpDescriptor(ISLAND_WIPE_TIMER_GET, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(ISLAND_WIPE_TIMER_SET, OpKind.ACTION, remoteAllowed = true, requiresConfirm = true),
            OpDescriptor(ISLAND_REMOTE_WIPE_SET, OpKind.ACTION, remoteAllowed = true, requiresConfirm = true),
            OpDescriptor(ISLAND_WIPE, OpKind.DESTRUCTIVE, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(PHONE_WIPE_SET, OpKind.ACTION, remoteAllowed = true, requiresConfirm = true),
            OpDescriptor(PHONE_WIPE, OpKind.DESTRUCTIVE, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(ISLAND_APPS_LIST, OpKind.READ, remoteAllowed = true, requiresConfirm = false),
            OpDescriptor(ISLAND_APP_SET, OpKind.ACTION, remoteAllowed = true, requiresConfirm = true),
            OpDescriptor(ISLAND_APP_PERMISSION, OpKind.ACTION, remoteAllowed = true, requiresConfirm = true),
        )

    fun descriptor(name: String): OpDescriptor? = ALL.firstOrNull { it.name == name }
}
