package com.victorious.launch.core.fleet

import com.victorious.launch.core.status.Freshness
import com.victorious.launch.core.status.PublishedTray
import com.victorious.launch.core.status.StatusFreshness
import com.victorious.launch.core.status.StatusTrayDomain
import com.victorious.launch.core.status.StatusTrayState
import com.victorious.launch.core.status.TrayTile

enum class FleetKind {
    MESH,
    VPN,
    BROWSER,
    MESSAGING,
    CONTROLLER,
    OTHER,
    ;

    val trayDomain: StatusTrayDomain?
        get() =
            when (this) {
                MESH -> StatusTrayDomain.MESH
                VPN -> StatusTrayDomain.VPN
                BROWSER -> StatusTrayDomain.BROWSER
                MESSAGING -> StatusTrayDomain.SMS
                else -> null
            }
}

enum class DashboardInstall {
    NOT_INSTALLED,
    INSTALLED,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNGRADE,
    UNTRUSTED,
}

enum class RunningKnowledge {
    RUNNING,
    NOT_RUNNING,
    UNKNOWN,
}

data class KnownFleetApp(
    val id: String,
    val name: String,
    val packages: List<String>,
    val kind: FleetKind,
    /** GitHub repo as owner/name, for the row's Open on GitHub link. */
    val repo: String? = null,
)

data class FleetDashboardRow(
    val id: String,
    val name: String,
    val packageName: String,
    val packages: List<String>,
    val kind: FleetKind,
    val install: DashboardInstall,
    val installedVersionName: String?,
    val installedVersionCode: Int?,
    val manifestVersionName: String?,
    val manifestVersionCode: Int?,
    val running: RunningKnowledge,
    val trayState: StatusTrayState?,
    val trayDetail: String?,
    val trayFreshness: Freshness?,
    val canLaunch: Boolean,
    val canInstallOrUpdate: Boolean,
    /** GitHub repo as owner/name, or null when none is known. */
    val repo: String? = null,
    /**
     * Not on this phone, and a loaded feed has nothing to download for it. False while no feed has
     * been read yet: without the feed nothing is known about downloads, and calling every app
     * Coming soon then hid the way to Install / Update.
     */
    val comingSoon: Boolean = false,
    /** When the feed's release for this app was published, for "Updated Dec 23". */
    val publishedAt: String? = null,
)

data class FleetDashboard(
    val pulledAtMs: Long,
    val trayFreshness: Freshness,
    val trayNote: String,
    val tiles: List<TrayTile>,
    val rows: List<FleetDashboardRow>,
    val hasManifest: Boolean,
    val usageAccess: Boolean,
)

object KnownFleetApps {
    val ALL: List<KnownFleetApp> =
        listOf(
            KnownFleetApp("mesh", "Victorious Mesh", listOf("com.victorious.mesh"), FleetKind.MESH, "Victorious93/victorious-mesh"),
            KnownFleetApp("mango", "VictorMango", listOf("com.victorious.mango"), FleetKind.OTHER, "Victorious93/victormango"),
            KnownFleetApp("browser", "Victorious Browser", listOf("com.victorious.browser"), FleetKind.BROWSER, "Victorious93/victorious-browser"),
            KnownFleetApp("sms", "VictorSMS", listOf("com.victorious.sms"), FleetKind.MESSAGING, "Victorious93/victorsms"),
            KnownFleetApp("controller", "DroidCommand AI", listOf("ai.droidcommand.app"), FleetKind.CONTROLLER, "Victorious93/droidcommand-AI"),
            KnownFleetApp("filemanager", "VictorFiles", listOf("ai.victorious.filemanager", "ai.victorious.filemanager.debug"), FleetKind.OTHER, "Victorious93/VictorFiles"),
            KnownFleetApp("cam", "VictorCam", listOf("com.victorious.cam"), FleetKind.OTHER, "Victorious93/victorcam"),
            KnownFleetApp("hackerai", "HackerAI Companion", listOf("ai.hackerai.companion"), FleetKind.OTHER, "Victorious93/HackerAI-Commander"),
            KnownFleetApp("pentestswarm", "Pentest Swarm", listOf("ai.pentestswarm.companion"), FleetKind.OTHER, "Victorious93/Pentest-Swarm-AI"),
            KnownFleetApp("edlcommander", "EDL Commander", listOf("ai.edlcommander.companion"), FleetKind.OTHER, "Victorious93/EDL-Commander"),
            KnownFleetApp("taskbar", "VictorTaskbar", listOf("com.victorious.taskbar"), FleetKind.OTHER, "Victorious93/victortaskbar"),
            KnownFleetApp("rootforge", "RootForge OS", listOf("ai.rootforge.os", "ai.rootforge.os.debug"), FleetKind.OTHER, "Victorious93/rootforge-os"),
            KnownFleetApp("identityshield", "IdentityShield", listOf("com.identityshield.companion"), FleetKind.OTHER, "Victorious93/KYC-AuditLab"),
            KnownFleetApp("keyboard", "Victorious Keyboard", listOf("com.victorious.keyboard", "com.victorious.keyboard.debug"), FleetKind.OTHER, "Victorious93/Victorious-Keyboard"),
            KnownFleetApp("spoof", "VictorSpoof", listOf("com.victorious.spoof"), FleetKind.OTHER, "Victorious93/victorspoof"),
            KnownFleetApp("victorbots", "VictorBots", listOf("com.victorious.bots"), FleetKind.OTHER, "Victorious93/VictorBots"),
            KnownFleetApp("victorsuite", "VictorSuite", listOf("com.termux"), FleetKind.OTHER, "Victorious93/VictorSuite"),
            KnownFleetApp("shizukuv", "ShizukuV", listOf("com.victorious.shizukuv"), FleetKind.OTHER, "Victorious93/ShizukuV"),
            // Added Dec 24, 2026 at Victorious's pick. Each shows as Coming soon until the feed has a download.
            KnownFleetApp("victorroot", "VictorRoot", listOf("com.victorious.victorroot"), FleetKind.OTHER, "Victorious93/VictorRoot"),
            KnownFleetApp("academy", "Victorious Academy", listOf("framework.victorious.networking.v2"), FleetKind.OTHER, "Victorious93/Victorious-Academy"),
            KnownFleetApp("notes", "VictorNotes", listOf("ai.victorious.notes", "ai.victorious.notes.debug"), FleetKind.OTHER, "Victorious93/VictorNotes"),
            KnownFleetApp("store", "Victorious Store", listOf("com.victorious.store", "com.victorious.store.debug"), FleetKind.OTHER, "Victorious93/VictoriousStore"),
            KnownFleetApp("tether", "Victorious Tether", listOf("com.victorious.tether"), FleetKind.OTHER, "Victorious93/VictorTether"),
            KnownFleetApp("victorauth", "VictorAuth", listOf("com.victorious.victorauth", "com.victorious.victorauth.debug"), FleetKind.OTHER, "Victorious93/VictorAuth"),
            KnownFleetApp("rustdeskv", "RustDeskV", listOf("com.victorious.rustdeskv"), FleetKind.OTHER, "Victorious93/rustdeskV"),
            KnownFleetApp("victordrax", "VictorDrax", listOf("com.victorious.victordrax"), FleetKind.OTHER, "Victorious93/victordrax"),
            KnownFleetApp("recovery", "VictorRecovery", listOf("com.victorious.recovery"), FleetKind.OTHER, "Victorious93/VictorRecovery-Companion"),
            KnownFleetApp("fleetguide", "Fleet Guide", listOf("ai.victorious.fleetguide"), FleetKind.OTHER, "Victorious93/Fleet-Guide"),
            KnownFleetApp("victorbase", "VictorBase", listOf("com.victorious.victorbase"), FleetKind.OTHER, "Victorious93/VictorBase"),
            KnownFleetApp("victorsignal", "VictorSignal", listOf("com.victorious.victorsignal"), FleetKind.OTHER, "Victorious93/VictorSignal"),
            KnownFleetApp("mindmap", "VictorMindMap", listOf("com.victorious.mindmap"), FleetKind.OTHER, "Victorious93/VictorMindMap"),
            KnownFleetApp("trade", "VictorTrade", listOf("com.victorious.trade"), FleetKind.OTHER, "Victorious93/victortrade"),
            KnownFleetApp("charge", "VictorCharge", listOf("com.victorious.charge"), FleetKind.OTHER, "Victorious93/VictorCharge"),
            KnownFleetApp("victorbreach", "VictorBreach", listOf("com.victorious.victorbreach"), FleetKind.OTHER, "Victorious93/VictorBreach"),
            // Added Dec 25, 2026 at Victorious's ask ("Where is Victor flash or Victorious Flash?"). The
            // Android app is the rooted phone-as-bootable-USB part of the repo; the desktop flasher isn't an APK.
            KnownFleetApp("flash", "Victorious Flash", listOf("com.victorious.flash.android"), FleetKind.OTHER, "Victorious93/victorious-flash"),
            // In the feed already; listed here too so they show before the feed is read.
            KnownFleetApp("pyraclaw", "Pyra Claw", listOf("com.victorious.pyraclaw"), FleetKind.OTHER, "Victorious93/pyra-claw"),
            KnownFleetApp("gps", "VictorGPS", listOf("com.victorious.gps"), FleetKind.OTHER, "Victorious93/victorgps"),
        )

    fun kindForPackage(packageName: String): FleetKind =
        ALL.firstOrNull { packageName in it.packages }?.kind ?: FleetKind.OTHER
}

/** Fleet apps on this phone that the update feed doesn't list, so Install / Update can't update them. */
object FleetOutsideFeed {
    fun installed(
        manifest: FleetManifest?,
        installed: Map<String, Pair<Int, String>>,
        known: List<KnownFleetApp> = KnownFleetApps.ALL,
    ): List<Pair<KnownFleetApp, String>> {
        val inFeed = manifest?.apps?.map { it.applicationId }?.toSet().orEmpty()
        return known
            .filterNot { app -> app.packages.any { it in inFeed } }
            .mapNotNull { app -> app.packages.firstOrNull { it in installed }?.let { app to (installed[it]?.second.orEmpty()) } }
            .filterNot { (app, _) -> app.packages.any { it in com.victorious.launch.core.launcher.AppClassifier.STANDALONE } }
    }

    /**
     * Fleet apps that are neither on this phone nor in the feed (no published release with an APK
     * yet), so Install / Update can list them as coming instead of leaving them out.
     */
    fun noBuildYet(
        manifest: FleetManifest?,
        installed: Map<String, Pair<Int, String>>,
        known: List<KnownFleetApp> = KnownFleetApps.ALL,
    ): List<KnownFleetApp> {
        val inFeed = manifest?.apps?.map { it.applicationId }?.toSet().orEmpty()
        return known
            .filterNot { app -> app.packages.any { it in inFeed || it in installed } }
            .filterNot { app -> app.packages.any { it in com.victorious.launch.core.launcher.AppClassifier.STANDALONE } }
            .sortedBy { it.name.lowercase() }
    }
}

object FleetDashboardFactory {
    fun build(
        manifest: FleetManifest?,
        installed: Map<String, Pair<Int, String>>,
        running: Set<String>?,
        tray: PublishedTray?,
        extraPins: Map<String, Collection<String>> = emptyMap(),
        nowMs: Long,
        trayNote: String = "",
        known: List<KnownFleetApp> = KnownFleetApps.ALL,
        /** The installed app's own label, per package. It wins over the names in this file. */
        labels: Map<String, String> = emptyMap(),
    ): FleetDashboard {
        val trayFreshness =
            if (tray == null) Freshness.EXPIRED else StatusFreshness.of(tray.pulledAtMs, nowMs)
        val tiles =
            listOf("mesh", "vpn", "browser", "sms").map { id ->
                tray?.tiles?.firstOrNull { it.id == id }
                    ?: TrayTile(
                        id = id,
                        domain = StatusTrayDomain.fromWire(id),
                        state = StatusTrayState.UNKNOWN,
                        detail = null,
                        freshness = Freshness.EXPIRED,
                        nodeId = null,
                    )
            }
        val manifestByPkg = manifest?.apps?.associateBy { it.applicationId }.orEmpty()
        val seen = mutableSetOf<String>()
        val rows = mutableListOf<FleetDashboardRow>()

        fun add(knownApp: KnownFleetApp?, manifestApp: FleetApp?) {
            val packages = (knownApp?.packages.orEmpty() + listOfNotNull(manifestApp?.applicationId)).distinct()
            val key = packages.joinToString(",")
            if (key in seen) return
            seen += key
            val installedPkg = packages.firstOrNull { it in installed }
            val pkg = installedPkg ?: manifestApp?.applicationId ?: packages.first()
            val live = installedPkg?.let { installed[it] }
            val plan =
                if (manifestApp != null) {
                    FleetPlanner.plan(
                        FleetManifest(1, manifest?.generatedAt.orEmpty(), listOf(manifestApp)),
                        installed,
                        extraPins,
                    ).first()
                } else {
                    null
                }
            val install =
                when {
                    plan != null ->
                        when (plan.state) {
                            FleetRowState.NOT_INSTALLED -> DashboardInstall.NOT_INSTALLED
                            FleetRowState.UP_TO_DATE -> DashboardInstall.UP_TO_DATE
                            FleetRowState.UPDATE_AVAILABLE -> DashboardInstall.UPDATE_AVAILABLE
                            FleetRowState.DOWNGRADE -> DashboardInstall.DOWNGRADE
                            FleetRowState.UNTRUSTED -> DashboardInstall.UNTRUSTED
                        }
                    live == null -> DashboardInstall.NOT_INSTALLED
                    else -> DashboardInstall.INSTALLED
                }
            val runningState =
                when {
                    running == null -> RunningKnowledge.UNKNOWN
                    live == null -> RunningKnowledge.NOT_RUNNING
                    packages.any { it in running } -> RunningKnowledge.RUNNING
                    else -> RunningKnowledge.NOT_RUNNING
                }
            val kind = knownApp?.kind ?: KnownFleetApps.kindForPackage(pkg)
            val domain = kind.trayDomain
            val tile = domain?.let { d -> tiles.firstOrNull { it.domain == d } }
            rows +=
                FleetDashboardRow(
                    id = knownApp?.id ?: manifestApp?.id ?: pkg,
                    name = installedPkg?.let { labels[it]?.trim()?.takeIf { l -> l.isNotEmpty() } } ?: knownApp?.name ?: manifestApp?.name ?: pkg,
                    packageName = pkg,
                    packages = packages,
                    kind = kind,
                    install = install,
                    installedVersionName = live?.second,
                    installedVersionCode = live?.first,
                    manifestVersionName = manifestApp?.versionName ?: plan?.app?.versionName,
                    manifestVersionCode = manifestApp?.versionCode ?: plan?.app?.versionCode,
                    running = runningState,
                    trayState = tile?.state,
                    trayDetail = tile?.detail,
                    trayFreshness = tile?.freshness,
                    canLaunch = live != null,
                    canInstallOrUpdate =
                        plan != null &&
                            plan.trusted &&
                            plan.state != FleetRowState.UP_TO_DATE,
                    repo = knownApp?.repo ?: manifestApp?.repo,
                    comingSoon = manifest != null && install == DashboardInstall.NOT_INSTALLED && manifestApp == null,
                    publishedAt = manifestApp?.publishedAt ?: plan?.app?.publishedAt,
                )
        }

        known
            .filterNot { app -> app.packages.any { it in com.victorious.launch.core.launcher.AppClassifier.STANDALONE } }
            .forEach { add(it, it.packages.firstNotNullOfOrNull { p -> manifestByPkg[p] }) }
        manifest?.apps?.forEach { app ->
            if (app.applicationId in com.victorious.launch.core.launcher.AppClassifier.STANDALONE) return@forEach
            if (known.none { app.applicationId in it.packages }) {
                add(null, app)
            }
        }

        return FleetDashboard(
            pulledAtMs = tray?.pulledAtMs ?: nowMs,
            trayFreshness = trayFreshness,
            trayNote = trayNote,
            tiles = tiles,
            rows = rows,
            hasManifest = manifest != null,
            usageAccess = running != null,
        )
    }

    fun installLabel(install: DashboardInstall): String =
        when (install) {
            DashboardInstall.NOT_INSTALLED -> "Not installed"
            DashboardInstall.INSTALLED -> "Installed"
            DashboardInstall.UP_TO_DATE -> "Up to date"
            DashboardInstall.UPDATE_AVAILABLE -> "Update available"
            DashboardInstall.DOWNGRADE -> "Installed is newer"
            DashboardInstall.UNTRUSTED -> "Untrusted"
        }

    fun runningLabel(running: RunningKnowledge, usageAccess: Boolean): String =
        when {
            !usageAccess || running == RunningKnowledge.UNKNOWN -> "Running: needs usage access"
            running == RunningKnowledge.RUNNING -> "Running"
            else -> "Not running"
        }

    fun tileLabel(tile: TrayTile): String {
        val name =
            when (tile.domain) {
                StatusTrayDomain.MESH -> "Mesh"
                StatusTrayDomain.VPN -> "VPN"
                StatusTrayDomain.BROWSER -> "Browser"
                StatusTrayDomain.SMS -> "Messaging"
                else -> tile.id
            }
        val state =
            when (tile.state) {
                StatusTrayState.OK -> "up"
                StatusTrayState.DEGRADED -> "degraded"
                StatusTrayState.DOWN -> "down"
                StatusTrayState.OFF -> "off"
                StatusTrayState.UNKNOWN -> "no data"
            }
        val freshness =
            when (tile.freshness) {
                Freshness.FRESH -> null
                Freshness.STALE -> "stale"
                Freshness.EXPIRED -> "drop"
            }
        return listOfNotNull(name, state, freshness).joinToString(" · ")
    }
}
