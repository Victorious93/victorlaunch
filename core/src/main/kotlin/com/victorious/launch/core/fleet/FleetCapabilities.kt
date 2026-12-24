package com.victorious.launch.core.fleet

/**
 * One owner per feature. When a fleet app that owns a feature VictorLaunch also has is
 * installed **and** its signing cert matches a pin, VictorLaunch hands that feature off to it
 * instead of running its own copy. Package name alone never counts: a stranger can install an
 * app under any package name, so an unpinned or mismatched app is reported and skipped.
 *
 * Pins come from [FleetInstallPins] plus the user's own extra pins. This table adds no pin.
 */
enum class FleetFeature(val title: String) {
    ASSISTANT("Assistant"),
    WEB("Web search"),
    PC_INPUT("PC keyboard & mouse"),
    MESH_VPN("Mesh VPN switch"),
    ROUTER_CONTROL("Router controls"),
    ROOT_MODULES("Root modules"),
}

data class FeatureOwner(
    val feature: FleetFeature,
    val appName: String,
    /** Checked in order; the first installed and pinned package wins. */
    val packages: List<String>,
    /** What VictorLaunch does with the feature once the fleet app owns it. */
    val handoff: String,
    /** What VictorLaunch does on its own when the fleet app is missing or unverified. */
    val builtIn: String,
    /**
     * True when the handoff needs a pinned cert: it passes something of the user's (a question,
     * a search) or controls something outside the phone (a router). A handoff that only opens the
     * app's own screen or shortcut passes nothing, so an installed app under the right package is
     * enough.
     */
    val needsPin: Boolean,
    /** Each provider's own name, when [packages] holds more than one app. */
    val names: Map<String, String> = emptyMap(),
) {
    fun nameOf(packageName: String?): String = packageName?.let { names[it] } ?: appName
}

enum class OwnerState {
    /** Installed and the cert matches a pin: VictorLaunch hands off. */
    HANDED_OFF,

    /**
     * Installed under the right package, but no pin matches its cert, and the handoff would pass
     * the user's data: VictorLaunch keeps its own.
     */
    UNVERIFIED,

    /** Not installed: VictorLaunch keeps its own. */
    NOT_INSTALLED,
}

data class FeatureStatus(
    val owner: FeatureOwner,
    val state: OwnerState,
    /** The package that matched, when one is installed. */
    val packageName: String?,
) {
    val handedOff: Boolean get() = state == OwnerState.HANDED_OFF

    fun line(): String =
        when (state) {
            OwnerState.HANDED_OFF -> "${owner.nameOf(packageName)} handles this: ${owner.handoff}"
            OwnerState.UNVERIFIED -> "${owner.nameOf(packageName)} is installed, but its signature isn't pinned, so VictorLaunch keeps its own: ${owner.builtIn}"
            OwnerState.NOT_INSTALLED -> "Install ${owner.appName} to hand this off. Until then: ${owner.builtIn}"
        }
}

object FleetCapabilities {
    const val DROIDCOMMAND = "ai.droidcommand.app"
    const val BROWSER = "com.victorious.browser"
    const val VICTORROOT = "com.victorious.victorroot"

    /**
     * The public contract a fleet app declares to own router control: an exported activity for
     * this action opens its router dashboard. Victorious Mesh can add it for its planned OpenWrt
     * dashboard; VictorMango also counts through its router VPN switch. Not a bridge op.
     */
    const val ROUTER_CONTROL_ACTION = "com.victorious.fleet.action.ROUTER_CONTROL"

    val OWNERS: List<FeatureOwner> =
        listOf(
            FeatureOwner(
                FleetFeature.ASSISTANT,
                "DroidCommand",
                listOf(DROIDCOMMAND),
                "Ask DroidCommand sends your question there; it asks you to allow each one and does all the AI work.",
                "the assistant button opens the phone's own assistant.",
                needsPin = true,
            ),
            FeatureOwner(
                FleetFeature.WEB,
                "Victorious Browser",
                listOf(BROWSER),
                "\"Search the web\" opens in Victorious Browser.",
                "\"Search the web\" opens in your default browser.",
                needsPin = true,
            ),
            FeatureOwner(
                FleetFeature.PC_INPUT,
                "Victorious Keyboard",
                PcInput.KEYBOARD_PACKAGES,
                "the PC keyboard & mouse widget opens its pairing screen.",
                "the widget offers to install Victorious Keyboard.",
                needsPin = false,
            ),
            FeatureOwner(
                FleetFeature.MESH_VPN,
                "Victorious Mesh",
                listOf(FleetVpnToggles.MESH_PACKAGE),
                "Mesh on and off sit in its long-press menu and on the Fleet page.",
                "no mesh switch.",
                needsPin = false,
            ),
            FeatureOwner(
                FleetFeature.ROUTER_CONTROL,
                "a router app such as Victorious Mesh or VictorMango",
                listOf(FleetVpnToggles.MESH_PACKAGE, FleetVpnToggles.MANGO_PACKAGE),
                "router VPN on and off, and its router controls, open from the Fleet page's VPN tile.",
                "no router controls.",
                needsPin = true,
                names = mapOf(FleetVpnToggles.MESH_PACKAGE to "Victorious Mesh", FleetVpnToggles.MANGO_PACKAGE to "VictorMango"),
            ),
            FeatureOwner(
                FleetFeature.ROOT_MODULES,
                "VictorRoot",
                listOf(VICTORROOT),
                "My modules gets a Manage in VictorRoot button; VictorLaunch only lists.",
                "My modules lists your modules and can't change them.",
                needsPin = false,
            ),
        )

    fun owner(feature: FleetFeature): FeatureOwner = OWNERS.first { it.feature == feature }

    /**
     * [installedCerts] maps each installed package to its signing-cert SHA-256s. [extraPins] are
     * the user's own pins, per package; a pin only vouches for the package it was added for.
     */
    fun status(
        feature: FleetFeature,
        installedCerts: Map<String, List<String>>,
        extraPins: Map<String, Collection<String>> = emptyMap(),
        /** Whether an installed package really offers [feature] right now (for router control). */
        offers: (String) -> Boolean = { true },
    ): FeatureStatus {
        val owner = owner(feature)
        val installed = owner.packages.filter { it in installedCerts && offers(it) }
        val trusted =
            installed.firstOrNull { pkg ->
                installedCerts[pkg].orEmpty().any { cert ->
                    FleetInstallPins.isTrusted(pkg, cert, extraPins[pkg].orEmpty().toList())
                }
            }
        return when {
            trusted != null -> FeatureStatus(owner, OwnerState.HANDED_OFF, trusted)
            installed.isNotEmpty() && !owner.needsPin -> FeatureStatus(owner, OwnerState.HANDED_OFF, installed.first())
            installed.isNotEmpty() -> FeatureStatus(owner, OwnerState.UNVERIFIED, installed.first())
            else -> FeatureStatus(owner, OwnerState.NOT_INSTALLED, null)
        }
    }

    fun all(
        installedCerts: Map<String, List<String>>,
        extraPins: Map<String, Collection<String>> = emptyMap(),
        offers: (FleetFeature, String) -> Boolean = { _, _ -> true },
    ): List<FeatureStatus> = FleetFeature.entries.map { f -> status(f, installedCerts, extraPins) { offers(f, it) } }

    /** Every package the table may look at, for the manifest's queries and for cert lookups. */
    val ALL_PACKAGES: List<String> get() = OWNERS.flatMap { it.packages }.distinct()
}
