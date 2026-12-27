package com.victorious.launch.core.addons

/**
 * Add-ons: small parts of VictorLaunch you switch on or off, each with its own widget, settings or
 * both. This is the list and the rules; the app draws the Add-ons page from it and asks [isOn]
 * before it shows an add-on's button, tile or widget. Only Root modules lists anything that needs
 * root, and it says so on its own screen when root isn't there.
 */
enum class AddOnId { NETWORK_MONITOR, ROUTER_VPN, PYRA_CLAW, ASSISTANT, SEARCH_EXTRAS, FLEET_STATUS, PC_INPUT, DEVICE_STATS, RECENTS, ROOT_MODULES }

/** Where an add-on's widget comes from, when it has one. */
sealed interface AddOnWidget {
    /** One of VictorLaunch's own widget providers, by class name relative to the app package. */
    data class Own(val providerClass: String) : AddOnWidget

    /** Another fleet app's widget provider, added through VictorLaunch's own widget host. */
    data class FleetApp(val packageName: String, val providerClass: String) : AddOnWidget
}

data class AddOn(
    val id: AddOnId,
    val title: String,
    val summary: String,
    /** On when nothing was saved yet. Add-ons that were always on before stay on. */
    val defaultOn: Boolean,
    /** Fleet apps it needs; any one of them is enough. Empty when it needs none. */
    val needsAnyOf: List<String> = emptyList(),
    /** What to call the app(s) above when one is missing. */
    val appName: String? = null,
    val widget: AddOnWidget? = null,
    /**
     * VictorLaunch's own widget providers that belong to this add-on, by class name relative to the
     * app package. Switching the add-on off takes them out of every widget list.
     */
    val providers: List<String> = emptyList(),
    /** False when the add-on has its own screen with its own switch and permissions. */
    val switchHere: Boolean = true,
)

/** Whether an add-on can work on this phone right now. */
sealed interface AddOnReadiness {
    data object Ready : AddOnReadiness

    /** None of [AddOn.needsAnyOf] is installed and signed with a pinned key. */
    data class NeedsApp(val appName: String) : AddOnReadiness
}

object AddOnCatalog {
    const val DROIDCOMMAND = "ai.droidcommand.app"
    const val MESH = "com.victorious.mesh"
    const val MANGO = "com.victorious.mango"
    const val PYRA_CLAW = "com.victorious.pyraclaw"

    val ALL: List<AddOn> =
        listOf(
            AddOn(
                AddOnId.FLEET_STATUS,
                "Fleet status",
                "Which fleet apps are installed, up to date or need an update",
                defaultOn = true,
                widget = AddOnWidget.Own(".widgets.HealthWidget"),
                providers = listOf(".widgets.HealthWidget", ".widgets.BrowserWidget", ".widgets.MessagingWidget"),
            ),
            AddOn(
                AddOnId.ASSISTANT,
                "DroidCommand assistant",
                "Ask DroidCommand AI from the search bar, an app's long-press menu and a widget with Chat, Toolbox, Notes and Automation",
                defaultOn = true,
                needsAnyOf = listOf(DROIDCOMMAND),
                appName = "DroidCommand AI",
                widget = AddOnWidget.Own(".widgets.DroidCommandWidget"),
                providers = listOf(".widgets.DroidCommandWidget"),
            ),
            AddOn(
                AddOnId.ROUTER_VPN,
                "Router VPN",
                "The VPN tile on the Fleet page and its router controls",
                defaultOn = true,
                needsAnyOf = listOf(MESH, MANGO),
                appName = "Victorious Mesh or VictorMango",
                widget = AddOnWidget.Own(".widgets.MeshVpnWidget"),
                providers = listOf(".widgets.MeshVpnWidget"),
            ),
            AddOn(
                AddOnId.PYRA_CLAW,
                "Pyra Claw dashboard",
                "Hub status, nodes online and your next timer, from the Pyra Claw app's widget",
                defaultOn = true,
                needsAnyOf = listOf(PYRA_CLAW),
                appName = "Pyra Claw",
                widget = AddOnWidget.FleetApp(PYRA_CLAW, "com.victorious.pyraclaw.widget.HubWidgetProvider"),
            ),
            AddOn(
                AddOnId.NETWORK_MONITOR,
                "Network Monitor",
                "Warns when the phone drops to 2G and shows the signal on a widget",
                defaultOn = false,
                widget = AddOnWidget.Own(".widgets.NetworkWidget"),
                switchHere = false,
            ),
            AddOn(
                AddOnId.SEARCH_EXTRAS,
                "Extra search results",
                "Calculator answers and a web search row under app results",
                defaultOn = true,
            ),
            AddOn(
                AddOnId.PC_INPUT,
                "PC keyboard and mouse",
                "A widget that opens Victorious Keyboard's PC control",
                defaultOn = true,
                widget = AddOnWidget.Own(".widgets.PcInputWidget"),
                providers = listOf(".widgets.PcInputWidget"),
            ),
            AddOn(
                AddOnId.DEVICE_STATS,
                "Device widgets",
                "Device info, root status, CPU, RAM, battery and heat on the home screen",
                defaultOn = true,
                widget = AddOnWidget.Own(".widgets.DeviceInfoWidget"),
                providers = listOf(".widgets.DeviceInfoWidget", ".widgets.DeviceRootWidget", ".widgets.DeviceResourcesWidget"),
            ),
            AddOn(
                AddOnId.RECENTS,
                "Recent apps",
                "Open Recents from a Home gesture, through VictorLaunch's gesture service. No root and no Usage Access",
                defaultOn = true,
                switchHere = false,
            ),
            AddOn(
                AddOnId.ROOT_MODULES,
                "Root modules",
                "Magisk, KernelSU and APatch modules, managed in VictorRoot. Says so when root isn't available",
                defaultOn = true,
                switchHere = false,
            ),
        )

    fun get(id: AddOnId): AddOn = ALL.first { it.id == id }

    /** Saved choice, or the add-on's default when nothing is saved. */
    fun isOn(id: AddOnId, saved: Map<AddOnId, Boolean>): Boolean = saved[id] ?: get(id).defaultOn

    /**
     * [trusted] holds the packages that are installed and signed with a pinned key, so an app that
     * only borrows a fleet package name can't make an add-on look ready.
     */
    fun readiness(addOn: AddOn, trusted: Set<String>): AddOnReadiness =
        when {
            addOn.needsAnyOf.isEmpty() -> AddOnReadiness.Ready
            addOn.needsAnyOf.any { it in trusted } -> AddOnReadiness.Ready
            else -> AddOnReadiness.NeedsApp(addOn.appName ?: addOn.needsAnyOf.first())
        }

    /** True when the add-on is switched on and has what it needs, so its parts should show. */
    fun active(id: AddOnId, saved: Map<AddOnId, Boolean>, trusted: Set<String>): Boolean =
        isOn(id, saved) && readiness(get(id), trusted) == AddOnReadiness.Ready

    /** Storage form: "ID=1,ID=0". Unknown or broken entries are dropped, so old saves still load. */
    fun encode(saved: Map<AddOnId, Boolean>): String =
        saved.entries.sortedBy { it.key.ordinal }.joinToString(",") { "${it.key.name}=${if (it.value) 1 else 0}" }

    fun decode(text: String?): Map<AddOnId, Boolean> =
        text.orEmpty().split(',').mapNotNull { part ->
            val (k, v) = part.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            val id = AddOnId.entries.firstOrNull { it.name == k.trim() } ?: return@mapNotNull null
            when (v.trim()) {
                "1" -> id to true
                "0" -> id to false
                else -> null
            }
        }.toMap()
}
