package com.victorious.launch.launcher

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.status.Freshness
import com.victorious.launch.core.status.PublishedTray
import com.victorious.launch.core.status.StatusFreshness
import com.victorious.launch.core.status.StatusTrayAggregator
import com.victorious.launch.core.status.StatusTrayState
import com.victorious.launch.core.status.TrayTile
import com.victorious.launch.fleet.FleetInstallScreen
import com.victorious.launch.help.HelpScreen
import com.victorious.launch.island.IslandManager
import com.victorious.launch.island.IslandScreen
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.mods.ModsScreen
import com.victorious.launch.network.NetworkScreen
import com.victorious.launch.lockdown.BiometricGate
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.notify.LocalNotificationBadges
import com.victorious.launch.notify.NotificationBadgeStore
import com.victorious.launch.url.UrlToolsActivity
import com.victorious.launch.settings.GestureSettingsScreen
import com.victorious.launch.settings.SettingsScreen
import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.audio.HeadsetButtonService
import com.victorious.launch.audio.HeadsetWatcher
import kotlinx.coroutines.flow.merge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.victorious.launch.status.ControllerClient
import com.victorious.launch.status.PullResult
import com.victorious.launch.widgets.FleetWidgets
import com.victorious.launch.widgets.TrayCache
import com.victorious.launch.theme.LocalFleetColors
import kotlinx.coroutines.delay

enum class Overlay {
    NONE,
    DRAWER,
    SETTINGS,
    HELP,
    FLEET,
    MODS,
    NETWORK,
    ISLAND,
    GESTURES,
    DOCK_ICONS,
    DEV,
    GITHUB,
    DEVICE,
    THEME_GALLERY,
    SETUP,
}

@Composable
fun HomeScreen(
    settings: AppSettings,
    catalog: AppCatalog,
    island: IslandManager,
    controller: ControllerClient,
    biometric: BiometricGate,
    activity: Activity,
    iconPack: IconPackManager,
    widgets: WidgetHostHolder,
) {
    // First-run setup guide opens by itself on a new install (core SetupGuide decides when).
    var overlay by remember {
        mutableStateOf(
            if (com.victorious.launch.setup.SetupChecks.takeAutoOpen(activity, settings)) Overlay.SETUP else Overlay.NONE,
        )
    }
    var drawerTab by remember { mutableStateOf(0) }
    var searchFocused by remember { mutableStateOf(false) }
    var layoutRev by remember { mutableStateOf(0) }
    var apps by remember { mutableStateOf(catalog.personal()) }
    var islandApps by remember { mutableStateOf(catalog.island()) }
    var tray by remember { mutableStateOf<PublishedTray?>(null) }
    var trayNote by remember { mutableStateOf("Waiting for the controller") }
    var radio by remember { mutableStateOf<TrayTile?>(null) }
    val aggregator = remember { StatusTrayAggregator() }
    val notificationBadges by NotificationBadgeStore.badges.collectAsState()
    LaunchedEffect(Unit) { IconOverrideStore.load(settings) }
    val iconOverrides by IconOverrideStore.overrides.collectAsState()

    // droidcommand-AI / external control: panel.open and layout.set land here.
    val remotePanel by com.victorious.launch.bridge.BridgeEvents.panel.collectAsState()
    val launchOpen by LauncherIntents.open.collectAsState()
    val remoteLayoutRev by com.victorious.launch.bridge.BridgeEvents.layoutRev.collectAsState()

    // Home pressed while home is showing: close an open panel, or let home go to its main page or run
    // the Home button action (Settings, Home gestures).
    val workspaceHomePresses = remember { kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    LaunchedEffect(Unit) {
        LauncherIntents.homePresses.collect {
            if (overlay != Overlay.NONE) {
                searchFocused = false
                overlay = Overlay.NONE
            } else {
                workspaceHomePresses.tryEmit(Unit)
            }
        }
    }

    val runBinding: (GestureBinding) -> Unit = { binding ->
        when (binding.action) {
            GestureAction.OPEN_DRAWER -> {
                searchFocused = false
                overlay = Overlay.DRAWER
            }
            GestureAction.OPEN_SEARCH -> {
                searchFocused = true
                overlay = Overlay.DRAWER
            }
            GestureAction.EXPAND_NOTIFICATIONS -> GestureActions.expandNotifications(activity)
            GestureAction.EXPAND_QUICK_SETTINGS -> GestureActions.expandQuickSettings(activity)
            GestureAction.OPEN_FLEET_TRAY -> overlay = Overlay.FLEET
            GestureAction.LAUNCH_APP ->
                binding.packageName?.let { pkg ->
                    // Gestures, icon swipes and headset buttons go through the same app lock as a
                    // tap on the icon; before this they opened locked apps with no prompt.
                    val locked = pkg in settings.launcherPreferences().lockedPackages
                    val homeInFront =
                        (activity as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
                    when (com.victorious.launch.core.launcher.LockedLaunch.decide(locked, homeInFront)) {
                        com.victorious.launch.core.launcher.LockedLaunch.OPEN -> GestureActions.launchPackage(activity, catalog, pkg)
                        com.victorious.launch.core.launcher.LockedLaunch.ASK -> {
                            val label = apps.firstOrNull { it.packageName == pkg }?.label ?: pkg
                            biometric.prompt(title = "Unlock $label", onOk = { GestureActions.launchPackage(activity, catalog, pkg) })
                        }
                        com.victorious.launch.core.launcher.LockedLaunch.REFUSE ->
                            android.widget.Toast.makeText(activity, "That app is locked. Open it from the home screen.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            GestureAction.LOCK_SCREEN -> GestureActions.lockScreen(activity)
            GestureAction.OPEN_RECENTS -> GestureActions.openRecents(activity)
            GestureAction.OPEN_TERMINAL, GestureAction.OPEN_TOOLBOX ->
                com.victorious.launch.core.launcher.FleetShortcuts.forAction(binding.action)?.let { GestureActions.openFleetShortcut(activity, it) }
            else -> Unit
        }
    }

    // Headset triggers: connect / disconnect and button presses (Settings, Home gestures, Headset section).
    LaunchedEffect(Unit) {
        merge(HeadsetWatcher.triggers, HeadsetButtonService.presses).collect { trigger ->
            val binding = GestureMap.resolve(trigger, settings.gestureBindings())
            if (binding.action == GestureAction.NOOP) return@collect
            val homeInFront =
                (activity as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
            if (GestureMap.needsHomeInFront(binding.action) && !homeInFront) return@collect
            runBinding(binding)
        }
    }
    LaunchedEffect(remotePanel) {
        val target =
            when (remotePanel) {
                null -> return@LaunchedEffect
                "home" -> Overlay.NONE
                "drawer" -> Overlay.DRAWER
                "island" -> Overlay.ISLAND
                "settings" -> Overlay.SETTINGS
                "help" -> Overlay.HELP
                "mods" -> Overlay.MODS
                "network" -> Overlay.NETWORK
                "fleet" -> Overlay.FLEET
                "gestures" -> Overlay.GESTURES
                else -> null
            }
        if (target != null) overlay = target
        com.victorious.launch.bridge.BridgeEvents.panel.value = null
    }
    LaunchedEffect(launchOpen) {
        val target =
            when (launchOpen) {
                null -> return@LaunchedEffect
                LauncherIntents.GITHUB -> Overlay.GITHUB
                LauncherIntents.DEVICE -> Overlay.DEVICE
                else -> null
            }
        if (target != null) overlay = target
        LauncherIntents.open.value = null
    }
    LaunchedEffect(remoteLayoutRev) {
        if (remoteLayoutRev > 0) layoutRev++
    }

    LaunchedEffect(Unit) {
        while (true) {
            apps = catalog.personal()
            if (autoPlaceNewApps(settings, apps)) layoutRev++
            islandApps = catalog.island()
            radio = localRadioTile(settings)
            when (val pull = controller.pullSnapshots()) {
                is PullResult.Ok -> {
                    tray = aggregator.publish(pull.snapshots)
                    TrayCache.save(tray!!)
                    FleetWidgets.updateAll(activity, tray)
                    trayNote =
                        if (pull.snapshots.isEmpty()) {
                            "Controller answered with an empty tray"
                        } else {
                            "Pulled ${pull.snapshots.size} node(s) from the controller"
                        }
                }
                PullResult.MissingController -> {
                    tray = aggregator.publish(emptyList())
                    trayNote = "DroidCommand AI is not installed"
                }
                PullResult.NotPaired -> {
                    tray = aggregator.publish(emptyList())
                    trayNote = "Not paired to the controller"
                }
                PullResult.Unauthorized -> {
                    tray = aggregator.publish(emptyList())
                    trayNote = "Controller cert does not match the pairing"
                }
                is PullResult.Unreachable -> {
                    tray = aggregator.publish(emptyList())
                    trayNote = "Controller unreachable: ${pull.reason}"
                }
                is PullResult.RemoteError -> {
                    tray = aggregator.publish(emptyList())
                    trayNote = "Controller error: ${pull.category}"
                }
            }
            delay(StatusFreshness.PULL_INTERVAL_MS)
        }
    }

    val iconShape = remember(layoutRev) { settings.homeLayout().iconShape.toComposeShape() }
    CompositionLocalProvider(
        LocalNotificationBadges provides notificationBadges,
        LocalIconOverrides provides iconOverrides,
        LocalIconShape provides iconShape,
    ) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            StatusStrip(tray, trayNote, radio)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val bar = LocalFleetColors.current
                IconButton(onClick = { overlay = Overlay.ISLAND }) {
                    Icon(Icons.Outlined.WorkOutline, contentDescription = "Island", tint = bar.secondary)
                }
                IconButton(onClick = { overlay = Overlay.DEV }) {
                    Icon(Icons.Outlined.DeveloperMode, contentDescription = "Developer panel", tint = bar.secondary)
                }
                IconButton(onClick = { overlay = Overlay.NETWORK }) {
                    Icon(Icons.Outlined.CellTower, contentDescription = "Network Monitor", tint = bar.primary)
                }
                IconButton(onClick = { overlay = Overlay.MODS }) {
                    Icon(Icons.Outlined.Extension, contentDescription = "Mods", tint = bar.secondary)
                }
                IconButton(onClick = { overlay = Overlay.HELP }) {
                    Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "Help", tint = bar.primary)
                }
                IconButton(onClick = { overlay = Overlay.SETTINGS }) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = bar.primary)
                }
            }
            LawnchairWorkspace(
                settings = settings,
                apps = apps,
                catalog = catalog,
                iconPack = iconPack,
                widgets = widgets,
                activity = activity,
                layoutRev = layoutRev,
                onLaunch = { app -> gatedLaunch(settings, biometric, app, catalog) },
                unlock = { title, onOk -> biometric.prompt(title = title, onOk = onOk) },
                onOpenDrawer = {
                    searchFocused = false
                    overlay = Overlay.DRAWER
                },
                onOpenSearch = {
                    searchFocused = true
                    overlay = Overlay.DRAWER
                },
                tray = tray,
                trayNote = trayNote,
                onOpenFleet = { overlay = Overlay.FLEET },
                onGesture = runBinding,
                homePresses = workspaceHomePresses,
            )
        }
        when (overlay) {
            Overlay.NONE -> Unit
            Overlay.DRAWER ->
                OverlayScrim {
                    AllAppsDrawer(
                        apps = apps,
                        islandApps = islandApps,
                        tab = drawerTab,
                        islandLocked = settings.launcherPreferences().islandTabLocked,
                        searchFocused = searchFocused,
                        catalog = catalog,
                        iconPack = iconPack,
                        iconPackPackage = settings.iconPackPackage(),
                        iconStyle = settings.iconStyle(),
                        onTab = { next ->
                            if (next == 1 && settings.launcherPreferences().islandTabLocked) {
                                biometric.prompt(
                                    title = "Unlock Island",
                                    onOk = { drawerTab = 1 },
                                )
                            } else {
                                drawerTab = next
                            }
                        },
                        onLaunch = { app -> gatedLaunch(settings, biometric, app, catalog) },
                        onPinWorkspace = { app ->
                            if (refuseIfLayoutLocked(settings, activity)) return@AllAppsDrawer
                            pinToWorkspace(settings, app)
                            layoutRev++
                        },
                        onPinDock = { app ->
                            if (refuseIfLayoutLocked(settings, activity)) return@AllAppsDrawer
                            val movedOut = pinToDock(settings, app, apps.map { it.packageName })
                            if (movedOut != null) {
                                val name = apps.firstOrNull { it.packageName == movedOut }?.label ?: movedOut
                                android.widget.Toast.makeText(activity, "Dock is full, so $name left the dock", android.widget.Toast.LENGTH_SHORT).show()
                            }
                            layoutRev++
                        },
                        onCreateFolder = { app ->
                            if (refuseIfLayoutLocked(settings, activity)) return@AllAppsDrawer
                            createFolderFromApp(settings, app)
                            layoutRev++
                        },
                        onAddToFolder = { app, folderId ->
                            if (refuseIfLayoutLocked(settings, activity)) return@AllAppsDrawer
                            settings.setWorkspace(
                                com.victorious.launch.core.launcher.WorkspacePages.addToFolder(
                                    settings.launcherPreferences().workspace,
                                    folderId,
                                    app.packageName,
                                ),
                            )
                            layoutRev++
                        },
                        onClose = { overlay = Overlay.NONE },
                        island = island,
                        activity = activity,
                        onOpenIsland = { overlay = Overlay.ISLAND },
                        onOpenUrlTools = { activity.startActivity(UrlToolsActivity.intent(activity)) },
                        settings = settings,
                    )
                }
            Overlay.SETTINGS ->
                OverlayScrim {
                    SettingsScreen(
                        settings = settings,
                        catalog = catalog,
                        island = island,
                        activity = activity,
                        unlock = { title, onOk -> biometric.prompt(title = title, onOk = onOk) },
                        onHelp = { overlay = Overlay.HELP },
                        onFleet = { overlay = Overlay.FLEET },
                        onMods = { overlay = Overlay.MODS },
                        onNetwork = { overlay = Overlay.NETWORK },
                        onIsland = { overlay = Overlay.ISLAND },
                        onGestures = { overlay = Overlay.GESTURES },
                        onDockIcons = { overlay = Overlay.DOCK_ICONS },
                        onGitHub = { overlay = Overlay.GITHUB },
                        onDevice = { overlay = Overlay.DEVICE },
                        onThemeGallery = { overlay = Overlay.THEME_GALLERY },
                        onSetup = { overlay = Overlay.SETUP },
                        onClose = { overlay = Overlay.NONE },
                    )
                }
            Overlay.SETUP ->
                OverlayScrim {
                    com.victorious.launch.setup.SetupScreen(
                        settings = settings,
                        island = island,
                        activity = activity,
                        onOpenSettings = { overlay = Overlay.SETTINGS },
                        onOpenFleet = { overlay = Overlay.FLEET },
                        onOpenIsland = { overlay = Overlay.ISLAND },
                        onClose = { overlay = Overlay.NONE },
                    )
                }
            Overlay.DEV ->
                OverlayScrim {
                    com.victorious.launch.dev.DevPanelScreen(
                        settings = settings,
                        activity = activity,
                        onClose = { overlay = Overlay.NONE },
                    )
                }
            Overlay.DOCK_ICONS ->
                OverlayScrim {
                    com.victorious.launch.settings.DockIconSettingsScreen(
                        settings = settings,
                        onClose = {
                            layoutRev++
                            overlay = Overlay.SETTINGS
                        },
                        onThemeGallery = { overlay = Overlay.THEME_GALLERY },
                    )
                }
            Overlay.GESTURES ->
                OverlayScrim {
                    GestureSettingsScreen(
                        settings = settings,
                        apps = apps,
                        activity = activity,
                        onClose = {
                            layoutRev++
                            overlay = Overlay.SETTINGS
                        },
                    )
                }
            Overlay.HELP ->
                OverlayScrim { HelpScreen(onClose = { overlay = Overlay.NONE }) }
            Overlay.FLEET ->
                OverlayScrim { FleetInstallScreen(activity = activity, onClose = { overlay = Overlay.NONE }) }
            Overlay.MODS ->
                OverlayScrim {
                    ModsScreen(
                        settings = settings,
                        catalog = catalog,
                        activity = activity,
                        onClose = { overlay = Overlay.NONE },
                    )
                }
            Overlay.NETWORK ->
                OverlayScrim {
                    NetworkScreen(
                        settings = settings,
                        activity = activity,
                        onClose = { overlay = Overlay.NONE },
                    )
                }
            Overlay.ISLAND ->
                OverlayScrim {
                    IslandScreen(
                        island = island,
                        catalog = catalog,
                        activity = activity,
                        onClose = { overlay = Overlay.NONE },
                    )
                }
            Overlay.GITHUB ->
                OverlayScrim {
                    com.victorious.launch.github.GitHubSettingsScreen(
                        activity = activity,
                        onClose = { overlay = Overlay.NONE },
                    )
                }
            Overlay.DEVICE ->
                OverlayScrim {
                    com.victorious.launch.device.DeviceSettingsScreen(
                        settings = settings,
                        activity = activity,
                        onClose = { overlay = Overlay.NONE },
                        onOpenDevPanel = { overlay = Overlay.DEV },
                    )
                }
            Overlay.THEME_GALLERY ->
                OverlayScrim {
                    com.victorious.launch.settings.ThemeGalleryScreen(
                        settings = settings,
                        activity = activity,
                        onClose = { overlay = Overlay.NONE },
                        onDockIcons = { overlay = Overlay.DOCK_ICONS },
                    )
                }
        }
    }
    }
}

private fun gatedLaunch(
    settings: AppSettings,
    biometric: BiometricGate,
    app: LaunchableApp,
    catalog: AppCatalog,
) {
    val locked = settings.launcherPreferences().lockedPackages.contains(app.packageName)
    settings.recordUse("app:" + app.component)
    if (locked) {
        biometric.prompt(
            title = "Unlock ${app.label}",
            onOk = { catalog.launch(app) },
        )
    } else {
        catalog.launch(app)
    }
}

@Composable
private fun OverlayScrim(content: @Composable () -> Unit) {
    val colors = LocalFleetColors.current
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background.copy(alpha = 0.96f)),
    ) { content() }
}

private fun localRadioTile(settings: AppSettings): TrayTile {
    val domain = VictorLaunchApp.instance.network.domainStatus()
    return TrayTile(
        id = "radio",
        domain = domain.name,
        state = domain.state,
        detail = domain.detail,
        freshness = if (settings.isNetworkMonitorEnabled()) Freshness.FRESH else Freshness.EXPIRED,
        nodeId = settings.nodeId(),
    )
}

@Composable
private fun StatusStrip(tray: PublishedTray?, note: String, radio: TrayTile?) {
    val colors = LocalFleetColors.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        Text(
            "VictorLaunch",
            color = colors.primary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
        )
        Text(note, color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (radio != null) {
                item(key = "radio") { StatusChip(radio) }
            }
            val tiles = tray?.tiles.orEmpty().filterNot { it.id == "network" }
            items(tiles, key = { it.id }) { tile -> StatusChip(tile) }
            item {
                CountChip(tray?.pairedNodeCount ?: 0, tray)
            }
        }
    }
}

@Composable
private fun StatusChip(tile: TrayTile) {
    val label =
        when (tile.id) {
            "mesh" -> "Mesh"
            "vpn" -> "VPN"
            "browser" -> "Browser proxy"
            "sms" -> "VictorSMS"
            "network", "radio" -> "Network"
            else -> tile.id
        }
    val stateText =
        when (tile.state) {
            StatusTrayState.OK -> "ok"
            StatusTrayState.DEGRADED -> "degraded"
            StatusTrayState.DOWN -> "down"
            StatusTrayState.UNKNOWN -> "no data"
            StatusTrayState.OFF -> "off"
        }
    val colors = LocalFleetColors.current
    val accent =
        when (tile.state) {
            StatusTrayState.UNKNOWN -> colors.muted
            StatusTrayState.OK -> if (tile.freshness == Freshness.STALE) colors.stale else colors.primary
            StatusTrayState.DEGRADED -> colors.stale
            StatusTrayState.DOWN -> colors.danger
            StatusTrayState.OFF -> colors.muted
        }
    Surface(shape = RoundedCornerShape(14.dp), color = colors.tile) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).width(110.dp)) {
            Text(label, color = colors.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(stateText, color = accent, fontSize = 11.sp)
            if (tile.freshness == Freshness.STALE) {
                Text("stale", color = colors.stale, fontSize = 10.sp)
            }
            val detail = tile.detail
            if (!detail.isNullOrBlank()) {
                Text(detail, color = colors.muted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CountChip(count: Int, tray: PublishedTray?) {
    val colors = LocalFleetColors.current
    Surface(shape = RoundedCornerShape(14.dp), color = colors.tile) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).width(110.dp)) {
            Text("Paired nodes", color = colors.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                if (tray == null) "—" else count.toString(),
                color = if (tray == null) colors.muted else colors.primary,
                fontSize = 11.sp,
            )
        }
    }
}

