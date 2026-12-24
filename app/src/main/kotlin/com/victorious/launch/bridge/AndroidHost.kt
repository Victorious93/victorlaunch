package com.victorious.launch.bridge

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.bridge.InstalledApp
import com.victorious.launch.core.bridge.LauncherHost
import com.victorious.launch.core.bridge.LayoutPatch
import com.victorious.launch.core.bridge.Panels
import com.victorious.launch.launcher.HomeActivity
import android.content.Intent
import com.victorious.launch.core.bridge.PairedNode
import com.victorious.launch.core.bridge.RunningResult
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.bridge.ownNodeHealth
import com.victorious.launch.core.protocol.ErrorCategory
import com.victorious.launch.core.protocol.TrustedPeers
import com.victorious.launch.core.status.NodeStatusSnapshot
import com.victorious.launch.network.NetworkStatusCodec
import com.victorious.launch.launcher.AppCatalog
import com.victorious.launch.prefs.AppSettings
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class AndroidHost(
    private val context: Context,
    private val settings: AppSettings,
    private val catalog: AppCatalog,
) : LauncherHost {
    override fun nodeId(): String = settings.nodeId()

    override fun nowMs(): Long = System.currentTimeMillis()

    override fun ownHealth(): NodeStatusSnapshot {
        val network =
            try {
                VictorLaunchApp.instance.network.domainStatus()
            } catch (_: Exception) {
                NetworkStatusCodec.domainStatus(
                    enabled = settings.isNetworkMonitorEnabled(),
                    permissionsReady = false,
                    sample = null,
                    latestAlert = null,
                )
            }
        return ownNodeHealth(settings.nodeId(), nowMs(), detail = "launcher process alive", network = network)
    }

    override fun preferences(): LauncherPreferences = settings.launcherPreferences()

    override fun fleetActions(): List<com.victorious.launch.core.fleet.FleetPublicAction> {
        val locked = settings.launcherPreferences().lockedPackages.toSet()
        return catalog.personal()
            .distinctBy { it.packageName }
            .filter { com.victorious.launch.core.fleet.FleetPublicActions.isFleetPackage(it.packageName) && it.packageName !in locked }
            .flatMap { app ->
                runCatching {
                    val shortcuts = com.victorious.launch.launcher.AppActions.shortcuts(context, app)
                    val capability = com.victorious.launch.fleet.FleetToggleResolver.capability(context, app.packageName, app.user)
                    com.victorious.launch.core.fleet.FleetPublicActions.extras(app.packageName, shortcuts.map { it.label }, capability)
                }.getOrDefault(emptyList())
            }
    }

    override fun openFleetAction(action: com.victorious.launch.core.fleet.FleetPublicAction): Boolean {
        // Runs only after the user tapped Allow; AppActions shows its own toast if the app refuses.
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            com.victorious.launch.launcher.AppActions.startPublic(context, action)
        }
        return true
    }

    override fun applyPreferences(prefs: LauncherPreferences) {
        settings.applyPreferences(prefs)
        settings.setExternalControlEnabled(false)
    }

    override fun installedPackages(): List<InstalledApp> =
        catalog.allLaunchable().map {
            InstalledApp(it.packageName, it.label, it.userSerial)
        }

    override fun layout(): JsonObject {
        val prefs = settings.launcherPreferences()
        return buildJsonObject {
            putJsonArray("dock") { prefs.dock.forEach { add(JsonPrimitive(it)) } }
            putJsonArray("workspace") {
                prefs.workspace.forEach { item ->
                    add(
                        buildJsonObject {
                            put("packageName", item.packageName)
                            put("x", item.x)
                            put("y", item.y)
                            put("page", item.page)
                            put("kind", item.kind)
                        },
                    )
                }
            }
            put("gridColumns", prefs.gridColumns)
        }
    }

    override fun setLayout(patch: LayoutPatch): JsonObject {
        patch.dock?.let { settings.setDock(it) }
        patch.workspace?.let { settings.setWorkspace(it) }
        patch.gridColumns?.let { settings.setGridColumns(it) }
        BridgeEvents.layoutRev.value = BridgeEvents.layoutRev.value + 1
        return layout()
    }

    override fun fleetPairs(): List<PairedNode> {
        val out = linkedMapOf<String, PairedNode>()
        TrustedPeers.ALL.filter { it.pinned }.forEach { peer ->
            val cert = peer.certSha256 ?: return@forEach
            out[TrustedPeers.normalize(peer.packageName + cert)] = PairedNode(peer.packageName, cert)
        }
        settings.pairedController()?.let { row ->
            out[TrustedPeers.normalize(row.packageName + row.certSha256)] =
                PairedNode(row.packageName, row.certSha256)
        }
        return out.values.toList()
    }

    override fun runningPackages(): RunningResult {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode =
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        if (mode != AppOpsManager.MODE_ALLOWED) {
            return RunningResult.Unavailable(ErrorCategory.PERMISSION)
        }
        val usm = context.getSystemService(UsageStatsManager::class.java)
            ?: return RunningResult.Unavailable(ErrorCategory.NOT_AVAILABLE)
        val end = System.currentTimeMillis()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 60_000L, end)
        if (stats == null) return RunningResult.Unavailable(ErrorCategory.NOT_AVAILABLE)
        val packages = stats.map { it.packageName }.distinct()
        return RunningResult.Ok(packages)
    }

    override fun launchApp(packageName: String): Boolean = catalog.launchPackage(packageName)

    override fun openPanel(panel: String): Boolean {
        if (!Panels.isKnown(panel)) return false
        BridgeEvents.panel.value = panel
        // Bring home to the front; HomeScreen consumes BridgeEvents.panel.
        return try {
            context.startActivity(
                Intent(context, HomeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
            true
        } catch (_: Exception) {
            // Still delivered next time home is visible.
            true
        }
    }

    override fun networkStatus(): JsonObject =
        try {
            VictorLaunchApp.instance.network.snapshotJson()
        } catch (_: Exception) {
            NetworkStatusCodec.disabledJson()
        }

    override fun islandWipeTimer(): JsonObject {
        val store = com.victorious.launch.island.wipe.InactivityWipeStore(context)
        val s = store.settings()
        val last = store.lastUnlock()
        val remaining =
            if (s.enabled && last != null) {
                com.victorious.launch.core.island.InactivityWipe.remainingMs(s, last, com.victorious.launch.island.wipe.InactivityWipeStore.now(context))
            } else {
                null
            }
        val notificationsOn =
            context.getSystemService(android.app.NotificationManager::class.java)?.areNotificationsEnabled() ?: false
        return buildJsonObject {
            put("available", true)
            put("enabled", s.enabled)
            put("timeout_hours", s.timeoutMs / com.victorious.launch.core.island.InactivityWipeSettings.HOUR_MS)
            remaining?.let { put("remaining_minutes", it / 60_000L) }
            put("work_profile", com.victorious.launch.island.IslandManager(context).hasWorkProfile())
            put("screen_lock", context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure ?: false)
            put("default_home", com.victorious.launch.setup.SetupChecks.isDefaultHome(context))
            put("warnings_can_show", notificationsOn)
            put("wipe_pending", store.wipeRequestedAtMs() > 0L || store.remoteWipeId() != null)
            put("remote_wipe_enabled", store.remoteWipeEnabled())
            put("phone_wipe_enabled", store.phoneWipeEnabled())
            put("phone_wipe_on_timer", store.phoneWipeOnTimer())
        }
    }

    override fun setPhoneWipe(settings: com.victorious.launch.core.island.PhoneWipeSettings): JsonObject {
        if (settings.enabled) {
            val app = runCatching { com.victorious.launch.VictorLaunchApp.instance.settings }.getOrNull()
            if (app == null || !app.isRootShellAllowed()) {
                throw com.victorious.launch.core.bridge.GateException(
                    ErrorCategory.NOT_AVAILABLE,
                    "turn on Allow root in VictorLaunch's Dev panel first",
                )
            }
            if (!com.victorious.launch.island.wipe.PhoneWiper.rootReady(context)) {
                throw com.victorious.launch.core.bridge.GateException(ErrorCategory.NOT_AVAILABLE, "su didn't give VictorLaunch root")
            }
            if (settings.onTimer) requireProtectable()
        }
        com.victorious.launch.island.wipe.InactivityWipeStore(context).setPhoneWipe(settings)
        return islandWipeTimer()
    }

    override fun wipePhoneRemotely(wipeId: String): JsonObject {
        if (!com.victorious.launch.island.wipe.InactivityWipeStore(context).phoneWipeEnabled()) {
            throw com.victorious.launch.core.bridge.GateException(ErrorCategory.CAPABILITY_OFF, "the whole-phone wipe is off on this phone")
        }
        val started = com.victorious.launch.island.wipe.InactivityWipeController.remotePhoneWipe(context, wipeId)
        return buildJsonObject {
            put("wipe_id", wipeId)
            put(
                "state",
                when (started) {
                    com.victorious.launch.island.wipe.InactivityWipeController.PhoneWipeStart.RESETTING -> "resetting"
                    com.victorious.launch.island.wipe.InactivityWipeController.PhoneWipeStart.ISLAND_INSTEAD -> "island_instead"
                    com.victorious.launch.island.wipe.InactivityWipeController.PhoneWipeStart.NOTHING_TO_ERASE -> "no_island"
                },
            )
        }
    }

    override fun setIslandRemoteWipe(enabled: Boolean): JsonObject {
        if (enabled) requireProtectable()
        com.victorious.launch.island.wipe.InactivityWipeStore(context).setRemoteWipeEnabled(enabled)
        return islandWipeTimer()
    }

    override fun wipeIslandRemotely(wipeId: String): JsonObject {
        if (!com.victorious.launch.island.wipe.InactivityWipeStore(context).remoteWipeEnabled()) {
            throw com.victorious.launch.core.bridge.GateException(ErrorCategory.CAPABILITY_OFF, "the remote wipe is off on this phone")
        }
        val started = com.victorious.launch.island.wipe.InactivityWipeController.remoteWipe(context, wipeId)
        return buildJsonObject {
            put("wipe_id", wipeId)
            put(
                "state",
                when (started) {
                    com.victorious.launch.island.wipe.InactivityWipeController.RemoteWipeStart.STARTED -> "wiping"
                    com.victorious.launch.island.wipe.InactivityWipeController.RemoteWipeStart.ALREADY_UNDER_WAY -> "already_wiping"
                    com.victorious.launch.island.wipe.InactivityWipeController.RemoteWipeStart.NO_ISLAND -> "no_island"
                },
            )
        }
    }

    override fun islandApps(): JsonObject {
        val island = com.victorious.launch.island.IslandManager(context)
        val user = island.workProfile()
        return buildJsonObject {
            put("available", true)
            put("work_profile", user != null)
            put("paused", user != null && island.isQuietMode())
            put(
                "apps",
                kotlinx.serialization.json.buildJsonArray {
                    if (user != null && !island.isQuietMode()) {
                        val apps = context.getSystemService(android.content.pm.LauncherApps::class.java)
                        runCatching { apps?.getActivityList(null, user).orEmpty() }.getOrDefault(emptyList())
                            .distinctBy { it.applicationInfo.packageName }
                            .sortedBy { it.label.toString().lowercase() }
                            .forEach { a ->
                                add(
                                    buildJsonObject {
                                        put("package", a.applicationInfo.packageName)
                                        put("label", a.label.toString().take(80))
                                        put(
                                            "suspended",
                                            (a.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SUSPENDED) != 0,
                                        )
                                    },
                                )
                            }
                    }
                },
            )
        }
    }

    override fun changeIslandApp(change: com.victorious.launch.core.island.IslandAppChange): JsonObject {
        val island = com.victorious.launch.island.IslandManager(context)
        if (!island.hasWorkProfile()) {
            throw com.victorious.launch.core.bridge.GateException(ErrorCategory.NOT_AVAILABLE, "there is no Island work profile")
        }
        if (island.isQuietMode()) {
            throw com.victorious.launch.core.bridge.GateException(ErrorCategory.NOT_AVAILABLE, "Island is paused; resume it first")
        }
        val sent =
            island.sendCommand(change.command.wire, change.packageName) {
                putExtra(com.victorious.launch.island.IslandCommandReceiver.EXTRA_PERMISSION, change.permission)
                putExtra(com.victorious.launch.island.IslandCommandReceiver.EXTRA_GRANT_STATE, change.grantState)
            }
        if (!sent) {
            // A work profile made by the Island app, Shelter or a company is not VictorLaunch's to change.
            throw com.victorious.launch.core.bridge.GateException(
                ErrorCategory.NOT_AVAILABLE,
                "this work profile was not made by VictorLaunch, so VictorLaunch leaves it alone",
            )
        }
        return buildJsonObject {
            put("package", change.packageName)
            put("command", change.command.wire)
            // Handed to Island's own copy of VictorLaunch; it doesn't answer back, so read island.apps.list to check.
            put("state", "sent")
        }
    }

    private fun requireProtectable() {
        if (!com.victorious.launch.island.IslandManager(context).hasWorkProfile()) {
            throw com.victorious.launch.core.bridge.GateException(ErrorCategory.NOT_AVAILABLE, "there is no Island work profile to protect")
        }
        if (context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure != true) {
            throw com.victorious.launch.core.bridge.GateException(ErrorCategory.NOT_AVAILABLE, "set a screen lock first")
        }
    }

    override fun setIslandWipeTimer(settings: com.victorious.launch.core.island.InactivityWipeSettings): JsonObject {
        if (settings.enabled) requireProtectable()
        val store = com.victorious.launch.island.wipe.InactivityWipeStore(context)
        store.setSettings(settings, com.victorious.launch.island.wipe.InactivityWipeStore.now(context))
        com.victorious.launch.island.wipe.InactivityWipeController.check(context)
        return islandWipeTimer()
    }
}
