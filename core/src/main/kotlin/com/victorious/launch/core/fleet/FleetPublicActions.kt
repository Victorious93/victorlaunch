package com.victorious.launch.core.fleet

/**
 * Extra long-press (and dashboard-tile) actions for fleet apps, limited to
 * **public** intents and to shortcuts the target app itself publishes.
 *
 * Mesh / Mango VPN toggles are resolved at runtime: a LauncherApps shortcut
 * is preferred, then a package+action activity, otherwise the item is hidden.
 * VictorLaunch never toggles silently and does not add a bridge op for this.
 */
enum class FleetActionKind {
    OPEN,
    INFO,
    SENDTO,
    VIEW,
    SHORTCUT,
    EXPLICIT,
}

data class FleetPublicAction(
    val id: String,
    val label: String,
    val packageName: String,
    val kind: FleetActionKind,
    val action: String,
    val dataUri: String? = null,
    val mimeType: String? = null,
    val shortcutId: String? = null,
    val activityClass: String? = null,
)

/** What the device currently exposes for one package. Empty means hide toggles. */
data class PublishedCapability(
    val shortcutIds: Set<String> = emptySet(),
    /** Action string → resolved activity class names (possibly empty if hidden). */
    val activities: Map<String, List<String>> = emptyMap(),
) {
    fun hasShortcut(id: String): Boolean = id in shortcutIds

    fun activityClasses(action: String): List<String> = activities[action].orEmpty()

    fun hasActivity(action: String): Boolean = activityClasses(action).isNotEmpty()
}

/** Announced public contracts for Victorious Mesh and VictorMango. Not a bridge op. */
object FleetVpnToggles {
    const val MESH_PACKAGE = "com.victorious.mesh"
    const val MANGO_PACKAGE = "com.victorious.mango"

    const val MESH_CONNECT_SHORTCUT = "mesh_connect"
    const val MESH_DISCONNECT_SHORTCUT = "mesh_disconnect"
    const val MESH_CONNECT_ACTION = "com.victorious.mesh.action.MESH_CONNECT"
    const val MESH_DISCONNECT_ACTION = "com.victorious.mesh.action.MESH_DISCONNECT"
    const val MESH_ACTIVITY_CLASS = "com.tailscale.ipn.launch.MeshControlActivity"

    // Victorious Mesh's router dashboard (victorious-mesh #48 to #50): router VPN on/off. The class
    // keeps Tailscale's com.tailscale.ipn namespace inside the com.victorious.mesh package.
    const val MESH_ROUTER_ON_SHORTCUT = "router_vpn_on"
    const val MESH_ROUTER_OFF_SHORTCUT = "router_vpn_off"
    const val MESH_ROUTER_ON_ACTION = "com.victorious.mesh.action.ROUTER_VPN_ON"
    const val MESH_ROUTER_OFF_ACTION = "com.victorious.mesh.action.ROUTER_VPN_OFF"
    const val MESH_ROUTER_ACTIVITY_CLASS = "com.tailscale.ipn.launch.RouterVpnActivity"

    const val MANGO_ON_SHORTCUT = "vpn_on"
    const val MANGO_OFF_SHORTCUT = "vpn_off"
    const val MANGO_ON_ACTION = "com.victorious.mango.action.VPN_ON"
    const val MANGO_OFF_ACTION = "com.victorious.mango.action.VPN_OFF"
    const val MANGO_TOGGLE_ACTION = "com.victorious.mango.action.VPN_TOGGLE"
    const val MANGO_ACTIVITY_CLASS = "com.victorious.mango.VpnToggleActivity"

    const val MESH_ON_LABEL = "Mesh VPN on"
    const val MESH_OFF_LABEL = "Mesh VPN off"
    const val MANGO_ON_LABEL = "Router VPN on"
    const val MANGO_OFF_LABEL = "Router VPN off"
    const val MANGO_TOGGLE_LABEL = "Router VPN on/off"

    val MESH_ACTIONS: List<String> = listOf(MESH_CONNECT_ACTION, MESH_DISCONNECT_ACTION, MESH_ROUTER_ON_ACTION, MESH_ROUTER_OFF_ACTION)
    val MANGO_ACTIONS: List<String> = listOf(MANGO_ON_ACTION, MANGO_OFF_ACTION, MANGO_TOGGLE_ACTION)
    val ALL_ACTIONS: List<String> = MESH_ACTIONS + MANGO_ACTIONS

    /** Mesh and router VPN switches. Listed over the bridge, but never opened by it. */
    fun isToggle(a: FleetPublicAction): Boolean =
        a.action in ALL_ACTIONS ||
            a.shortcutId in setOf(MESH_CONNECT_SHORTCUT, MESH_DISCONNECT_SHORTCUT, MESH_ROUTER_ON_SHORTCUT, MESH_ROUTER_OFF_SHORTCUT, MANGO_ON_SHORTCUT, MANGO_OFF_SHORTCUT) ||
            a.packageName in setOf(MESH_PACKAGE, MANGO_PACKAGE) && a.kind != FleetActionKind.OPEN && a.kind != FleetActionKind.INFO

    fun packageForTrayDomain(domain: String): String? =
        when (domain) {
            "mesh" -> MESH_PACKAGE
            "vpn" -> MANGO_PACKAGE
            else -> null
        }

    fun announcedClass(packageName: String): String? =
        when (packageName) {
            MESH_PACKAGE -> MESH_ACTIVITY_CLASS
            MANGO_PACKAGE -> MANGO_ACTIVITY_CLASS
            else -> null
        }

    /**
     * Router VPN on/off from whichever router app owns router control: Victorious Mesh's router
     * dashboard, or VictorMango. Empty when the app hasn't published them. Each app shows its own
     * confirm screen; nothing flips silently.
     */
    fun routerActionsFor(packageName: String, capability: PublishedCapability): List<FleetPublicAction> =
        when (packageName) {
            MESH_PACKAGE ->
                listOfNotNull(
                    resolve("mesh_router_on", MANGO_ON_LABEL, packageName, MESH_ROUTER_ON_SHORTCUT, MESH_ROUTER_ON_ACTION, capability, MESH_ROUTER_ACTIVITY_CLASS),
                    resolve("mesh_router_off", MANGO_OFF_LABEL, packageName, MESH_ROUTER_OFF_SHORTCUT, MESH_ROUTER_OFF_ACTION, capability, MESH_ROUTER_ACTIVITY_CLASS),
                )
            MANGO_PACKAGE -> actionsFor(packageName, capability)
            else -> emptyList()
        }

    fun actionsFor(
        packageName: String,
        capability: PublishedCapability,
        preferredClass: String? = announcedClass(packageName),
    ): List<FleetPublicAction> {
        return when (packageName) {
            MESH_PACKAGE ->
                listOfNotNull(
                    resolve(
                        id = "mesh_on",
                        label = MESH_ON_LABEL,
                        packageName = packageName,
                        shortcutId = MESH_CONNECT_SHORTCUT,
                        action = MESH_CONNECT_ACTION,
                        capability = capability,
                        preferredClass = preferredClass,
                    ),
                    resolve(
                        id = "mesh_off",
                        label = MESH_OFF_LABEL,
                        packageName = packageName,
                        shortcutId = MESH_DISCONNECT_SHORTCUT,
                        action = MESH_DISCONNECT_ACTION,
                        capability = capability,
                        preferredClass = preferredClass,
                    ),
                )
            MANGO_PACKAGE -> {
                val onOff =
                    listOfNotNull(
                        resolve(
                            id = "mango_on",
                            label = MANGO_ON_LABEL,
                            packageName = packageName,
                            shortcutId = MANGO_ON_SHORTCUT,
                            action = MANGO_ON_ACTION,
                            capability = capability,
                            preferredClass = preferredClass,
                        ),
                        resolve(
                            id = "mango_off",
                            label = MANGO_OFF_LABEL,
                            packageName = packageName,
                            shortcutId = MANGO_OFF_SHORTCUT,
                            action = MANGO_OFF_ACTION,
                            capability = capability,
                            preferredClass = preferredClass,
                        ),
                    )
                if (onOff.isNotEmpty()) {
                    onOff
                } else {
                    listOfNotNull(
                        resolve(
                            id = "mango_toggle",
                            label = MANGO_TOGGLE_LABEL,
                            packageName = packageName,
                            shortcutId = null,
                            action = MANGO_TOGGLE_ACTION,
                            capability = capability,
                            preferredClass = preferredClass,
                        ),
                    )
                }
            }
            else -> emptyList()
        }
    }

    /**
     * Prefer a published shortcut id, else a resolvable package+action activity,
     * else hide. [shortcutId] may be null (toggle-only).
     */
    fun resolve(
        id: String,
        label: String,
        packageName: String,
        shortcutId: String?,
        action: String,
        capability: PublishedCapability,
        preferredClass: String? = null,
    ): FleetPublicAction? {
        if (!shortcutId.isNullOrBlank() && capability.hasShortcut(shortcutId)) {
            return FleetPublicAction(
                id = id,
                label = label,
                packageName = packageName,
                kind = FleetActionKind.SHORTCUT,
                action = action,
                shortcutId = shortcutId,
            )
        }
        if (!capability.hasActivity(action)) return null
        val classes = capability.activityClasses(action)
        val chosen =
            when {
                preferredClass != null && preferredClass in classes -> preferredClass
                else -> classes.firstOrNull()
            }
        return FleetPublicAction(
            id = id,
            label = label,
            packageName = packageName,
            kind = FleetActionKind.EXPLICIT,
            action = action,
            activityClass = chosen,
        )
    }
}

object FleetPublicActions {
    const val ACTION_MAIN = "android.intent.action.MAIN"
    const val ACTION_INFO = "android.settings.APPLICATION_DETAILS_SETTINGS"
    const val ACTION_SENDTO = "android.intent.action.SENDTO"
    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val ACTION_DIAL = "android.intent.action.DIAL"

    fun isFleetPackage(packageName: String): Boolean =
        KnownFleetApps.ALL.any { packageName in it.packages }

    /**
     * Safe extras for [packageName]. [shortcutLabels] are already shown in the
     * menu from LauncherApps; matching labels on catalog intents are not
     * duplicated. [capability] is required for Mesh / Mango toggles; when it is
     * missing or empty those items are hidden.
     */
    fun extras(
        packageName: String,
        shortcutLabels: List<String> = emptyList(),
        capability: PublishedCapability = PublishedCapability(),
    ): List<FleetPublicAction> {
        if (!isFleetPackage(packageName)) return emptyList()
        val skip = shortcutLabels.map { it.trim().lowercase() }.toSet()
        val out = mutableListOf<FleetPublicAction>()
        out +=
            FleetPublicAction(
                id = "open",
                label = "Open",
                packageName = packageName,
                kind = FleetActionKind.OPEN,
                action = ACTION_MAIN,
            )
        catalogIntents(packageName).forEach { action ->
            val label = action.label.lowercase()
            if (skip.none { s -> s == label || s in label || label in s }) {
                out += action
            }
        }
        val usedShortcutIds = mutableSetOf<String>()
        FleetVpnToggles.actionsFor(packageName, capability).forEach { action ->
            action.shortcutId?.let { usedShortcutIds += it }
            out += action
        }
        return out
    }

    /** Shortcut ids already claimed by a resolved toggle, so the menu can skip them. */
    fun claimedShortcutIds(actions: List<FleetPublicAction>): Set<String> =
        actions.mapNotNull { it.shortcutId }.toSet()

    /** Public, no-permission intents we know about (not including runtime-resolved toggles). */
    fun catalogIntents(packageName: String): List<FleetPublicAction> {
        return when (packageName) {
            "com.victorious.sms" ->
                listOf(
                    FleetPublicAction(
                        id = "sms_compose",
                        label = "Compose SMS",
                        packageName = packageName,
                        kind = FleetActionKind.SENDTO,
                        action = ACTION_SENDTO,
                        dataUri = "smsto:",
                    ),
                    // VictorSMS is also a phone app: its keypad takes the public ACTION_DIAL. It
                    // only opens the keypad; nothing is dialled until you press call there.
                    FleetPublicAction(
                        id = "sms_dial",
                        label = "Open dialer",
                        packageName = packageName,
                        kind = FleetActionKind.VIEW,
                        action = ACTION_DIAL,
                        dataUri = null,
                    ),
                )
            "com.victorious.browser" ->
                listOf(
                    FleetPublicAction(
                        id = "browser_view",
                        label = "Open new tab",
                        packageName = packageName,
                        kind = FleetActionKind.VIEW,
                        action = ACTION_VIEW,
                        dataUri = "https://",
                    ),
                )
            else -> emptyList()
        }
    }

    fun infoAction(packageName: String): FleetPublicAction =
        FleetPublicAction(
            id = "info",
            label = "App info",
            packageName = packageName,
            kind = FleetActionKind.INFO,
            action = ACTION_INFO,
            dataUri = "package:$packageName",
        )
}
