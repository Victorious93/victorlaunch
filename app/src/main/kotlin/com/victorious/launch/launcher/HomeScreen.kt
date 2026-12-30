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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Apps
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.DeveloperMode
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MoreHoriz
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
import com.victorious.launch.ui.homeInsets
import com.victorious.launch.ui.pageInsets
import com.victorious.launch.ui.topScrim
import com.victorious.launch.ui.StatusPill
import com.victorious.launch.ui.PillTone
import com.victorious.launch.ui.OnWallpaper
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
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
    MY_MODULES,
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
    // Guest mode: only the allowed apps, nothing else, until you leave with fingerprint or PIN.
    val guest by GuestModeStore.state(settings).collectAsState()
    guest?.takeIf { it.enabled }?.let { g ->
        var guestApps by remember { mutableStateOf(InstalledAppsCache.load(activity).filterNot { it.isWorkProfile }) }
        val guestOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        LaunchedEffect(guestOwner) {
            // Only while guest home is on screen, and off the main thread.
            guestOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                var firstPass = true
                while (true) {
                    // Load straight away when nothing was cached; otherwise refresh every 5 seconds.
                    if (!firstPass || guestApps.isNotEmpty()) kotlinx.coroutines.delay(5_000)
                    firstPass = false
                    val fresh = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { catalog.personal() }
                    if (fresh != guestApps) guestApps = fresh
                }
            }
        }
        GuestHome(g, settings, guestApps, catalog, biometric, activity)
        return
    }
    // First-run setup guide opens by itself on a new install (core SetupGuide decides when).
    var overlay by remember {
        mutableStateOf(
            if (com.victorious.launch.setup.SetupChecks.takeAutoOpen(activity, settings)) Overlay.SETUP else Overlay.NONE,
        )
    }
    var drawerTab by remember { mutableStateOf(0) }
    var searchFocused by remember { mutableStateOf(false) }
    var drawerVoice by remember { mutableStateOf(false) }
    var layoutRev by remember { mutableStateOf(0) }
    // The STARTED refresh below loads both profiles in one background scan. Start from the last
    // list Home showed, so dock and workspace pins are on the first frame when Home is created
    // again (activity recreated, or the launcher restarted after another app was in front)
    // instead of staying empty until that scan finishes.
    val cachedApps = remember { InstalledAppsCache.load(activity) }
    var apps by remember { mutableStateOf(cachedApps.filterNot { it.isWorkProfile }) }
    var islandApps by remember {
        mutableStateOf(if (settings.isIslandHidden()) emptyList() else cachedApps.filter { it.isWorkProfile })
    }
    var tray by remember { mutableStateOf<PublishedTray?>(null) }
    var trayNote by remember { mutableStateOf("Waiting for the controller") }
    // A short, friendly controller state for the home header; null shows nothing.
    var controllerPill by remember { mutableStateOf<Pair<String, PillTone>?>(null) }
    // The Network chip follows this phone's default network (Wi-Fi, mobile, Ethernet, VPN, offline).
    val networkChip = rememberHomeNetworkChip()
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
    // Home pressed in another app: if that app was opened from the drawer, land on home, not back in
    // the drawer. Screens that hold work in progress (Settings, the setup guide, GitHub sign-in) stay
    // open, because people leave them for Android settings or a browser and come back; the next Home
    // press closes them as before.
    LaunchedEffect(Unit) {
        LauncherIntents.homeReturns.collect {
            if (overlay == Overlay.DRAWER) {
                searchFocused = false
                drawerVoice = false
                overlay = Overlay.NONE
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
            GestureAction.APP_SHORTCUT ->
                GestureMap.shortcutOf(binding)?.let { (pkg, id) ->
                    // Same app lock as a tap on the app's icon.
                    val locked = pkg in settings.launcherPreferences().lockedPackages
                    val homeInFront =
                        (activity as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
                    when (com.victorious.launch.core.launcher.LockedLaunch.decide(locked, homeInFront)) {
                        com.victorious.launch.core.launcher.LockedLaunch.OPEN -> GestureActions.startShortcut(activity, pkg, id)
                        com.victorious.launch.core.launcher.LockedLaunch.ASK -> {
                            val label = apps.firstOrNull { it.packageName == pkg }?.label ?: pkg
                            biometric.prompt(title = "Unlock $label", onOk = { GestureActions.startShortcut(activity, pkg, id) })
                        }
                        com.victorious.launch.core.launcher.LockedLaunch.REFUSE ->
                            android.widget.Toast.makeText(activity, "That app is locked. Open it from the home screen.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            GestureAction.LOCK_SCREEN -> GestureActions.lockScreen(activity)
            GestureAction.OPEN_RECENTS -> GestureActions.openRecents(activity)
            GestureAction.OPEN_TERMINAL, GestureAction.OPEN_TOOLBOX, GestureAction.ASK_DROIDCOMMAND ->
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
                "island" -> if (settings.isIslandHidden()) Overlay.NONE else Overlay.ISLAND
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
                LauncherIntents.NETWORK -> Overlay.NETWORK
                LauncherIntents.FLEET -> Overlay.FLEET
                LauncherIntents.ADD_ONS -> {
                    com.victorious.launch.settings.SettingsNav.lastPage = com.victorious.launch.core.settings.SettingsPage.ADDONS
                    Overlay.SETTINGS
                }
                else -> null
            }
        if (target != null) overlay = target
        LauncherIntents.open.value = null
    }
    LaunchedEffect(remoteLayoutRev) {
        if (remoteLayoutRev > 0) layoutRev++
    }

    // A category picked in an app's menu re-sorts the drawer at once.
    LaunchedEffect(CategoryEdits.rev) {
        if (CategoryEdits.rev > 0) {
            apps = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { catalog.personal() }
        }
    }
    // Refresh apps and the fleet tray only while home is on screen. Before 2026-12-24 this loop ran
    // every 15 seconds for as long as the launcher lived, screen off included, read every app's
    // label on the main thread and left a binding to DroidCommand AI behind on each pass.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
        while (true) {
            val hideIsland = settings.isIslandHidden()
            val loaded =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val all = catalog.allLaunchable()
                    all.filterNot { it.isWorkProfile } to (if (hideIsland) emptyList() else all.filter { it.isWorkProfile })
                }
            // Keep the last shown list for the next time Home is created. A hidden Island is left
            // out of the scan, so keep whatever Island apps were cached before.
            InstalledAppsCache.save(
                activity,
                loaded.first + (if (hideIsland) InstalledAppsCache.load(activity).filter { it.isWorkProfile } else loaded.second),
            )
            if (loaded.first != apps) apps = loaded.first
            if (loaded.second != islandApps) islandApps = loaded.second
            if (autoPlaceNewApps(settings, apps)) layoutRev++
            when (val pull = controller.pullSnapshots()) {
                is PullResult.Ok -> {
                    tray = aggregator.publish(pull.snapshots)
                    TrayCache.save(tray!!)
                    controllerPill = "Fleet linked" to PillTone.GOOD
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
                    controllerPill = null
                }
                PullResult.NotPaired -> {
                    tray = aggregator.publish(emptyList())
                    trayNote = "Not paired to the controller"
                    controllerPill = null
                }
                PullResult.Unauthorized -> {
                    tray = aggregator.publish(emptyList())
                    trayNote = "Controller cert does not match the pairing"
                    controllerPill = "Controller key changed" to PillTone.BAD
                }
                is PullResult.Unreachable -> {
                    tray = aggregator.publish(emptyList())
                    trayNote = "Controller unreachable: ${pull.reason}"
                    controllerPill = "Controller offline" to PillTone.WARN
                }
                is PullResult.RemoteError -> {
                    tray = aggregator.publish(emptyList())
                    trayNote = "Controller error: ${pull.category}"
                    controllerPill = "Controller error" to PillTone.BAD
                }
            }
            delay(StatusFreshness.PULL_INTERVAL_MS)
        }
        }
    }

    // Safe Mode after repeated startup failures: Personal Space, optional panels hidden.
    var safeStartup by remember(settings) { mutableStateOf(settings.isSafeStartup()) }
    var activeSpace by remember(settings) {
        mutableStateOf(if (safeStartup) AppSettings.HomeSpace.PERSONAL else settings.selectedSpace())
    }
    var restoreRevision by remember { mutableStateOf(0) }
    val homeSettings = remember(settings, activeSpace) { settings.forHome(activeSpace) }
    val iconShape = remember(layoutRev) { settings.homeLayout().iconShape.toComposeShape() }
    CompositionLocalProvider(
        LocalNotificationBadges provides notificationBadges,
        LocalIconOverrides provides iconOverrides,
        LocalIconShape provides iconShape,
    ) {
    Box(Modifier.fillMaxSize()) {
        // Darkens the top of the wallpaper so the status row and toolbar read on bright art.
        if (overlay == Overlay.NONE) {
            Box(Modifier.fillMaxWidth().height(220.dp).background(topScrim()))
        }
        OnWallpaper {
        Column(
            Modifier
                .fillMaxSize()
                // While a screen is open on top, the home page stays composed but is not drawn,
                // so its text never shows through the screen above it.
                .graphicsLayer { alpha = if (overlay == Overlay.NONE) 1f else 0f }
                .homeInsets()
                .padding(horizontal = 16.dp),
        ) {
            HomeHeader(
                tray = tray,
                networkChip = networkChip,
                controller = controllerPill,
                onIsland = if (settings.isIslandHidden()) null else ({ overlay = Overlay.ISLAND }),
                onDev = if (safeStartup) null else ({ overlay = Overlay.DEV }),
                onNetwork = if (safeStartup) null else ({ overlay = Overlay.NETWORK }),
                onMods = if (safeStartup) null else ({ overlay = Overlay.MODS }),
                onMyModules = { overlay = Overlay.MY_MODULES },
                onHelp = { overlay = Overlay.HELP },
                onSettings = { overlay = Overlay.SETTINGS },
            )
            if (!safeStartup && overlay == Overlay.NONE) {
                com.victorious.launch.update.SelfUpdateBanner(activity) {
                    com.victorious.launch.settings.SettingsNav.lastPage =
                        com.victorious.launch.core.settings.SettingsPage.SYSTEM
                    overlay = Overlay.SETTINGS
                }
            }
            if (safeStartup) {
                SafeStartupBanner(
                    canRestore = settings.hasLastWorkingLayout(),
                    onRestore = {
                        if (settings.restoreLastWorkingLayout()) {
                            settings.setSafeStartupState(
                                com.victorious.launch.core.launcher.SafeStartup.exitSafeMode(settings.safeStartupState()),
                            )
                            activity.recreate()
                        } else {
                            android.widget.Toast.makeText(activity, "The kept layout can't be read", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onExit = {
                        settings.setSafeStartupState(
                            com.victorious.launch.core.launcher.SafeStartup.exitSafeMode(settings.safeStartupState()),
                        )
                        safeStartup = false
                        activeSpace = settings.selectedSpace()
                    },
                )
            }
            androidx.compose.runtime.key(activeSpace, restoreRevision) {
            LawnchairWorkspace(
                settings = homeSettings,
                onRestored = { restoreRevision++ },
                safeStartup = safeStartup,
                onDeveloper = { if (!safeStartup && !settings.isSafeStartup()) overlay = Overlay.DEV },
                onSpace = { target ->
                    if (safeStartup && target != AppSettings.HomeSpace.PERSONAL) {
                        android.widget.Toast.makeText(activity, "Safe Mode stays on Personal", android.widget.Toast.LENGTH_SHORT).show()
                    } else if (settings.selectSpace(target)) {
                        activeSpace = target
                    } else {
                        android.widget.Toast.makeText(activity, "Could not load this Space", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                // Island apps too, so pins from the work profile resolve (by pin id, see PinIds).
                apps = apps + islandApps,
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
                onOpenVoice = {
                    searchFocused = true
                    drawerVoice = true
                    overlay = Overlay.DRAWER
                },
                tray = tray,
                trayNote = trayNote,
                onOpenFleet = { overlay = Overlay.FLEET },
                onGesture = runBinding,
                homePresses = workspaceHomePresses,
            )
            }
        }
        }
        when (overlay) {
            Overlay.NONE -> Unit
            Overlay.DRAWER ->
                OverlayScrim {
                    AllAppsDrawer(
                        apps = apps,
                        islandApps = islandApps,
                        islandHidden = homeSettings.isIslandHidden(),
                        tab = if (homeSettings.isIslandHidden()) 0 else drawerTab,
                        islandLocked = homeSettings.launcherPreferences().islandTabLocked,
                        searchFocused = searchFocused,
                        startWithVoice = drawerVoice,
                        onVoiceStarted = { drawerVoice = false },
                        catalog = catalog,
                        iconPack = iconPack,
                        iconPackPackage = homeSettings.iconPackPackage(),
                        iconStyle = homeSettings.iconStyle(),
                        onTab = { next ->
                            if (next == 1 && homeSettings.launcherPreferences().islandTabLocked) {
                                biometric.prompt(
                                    title = "Unlock Island",
                                    onOk = { drawerTab = 1 },
                                )
                            } else {
                                drawerTab = next
                            }
                        },
                        onLaunch = { app -> gatedLaunch(homeSettings, biometric, app, catalog) },
                        unlock = { title, onOk -> biometric.prompt(title = title, onOk = onOk) },
                        onPinWorkspace = { app ->
                            if (refuseIfLayoutLocked(homeSettings, activity)) return@AllAppsDrawer
                            pinToWorkspace(homeSettings, app)
                            layoutRev++
                        },
                        onPinDock = { app ->
                            if (refuseIfLayoutLocked(homeSettings, activity)) return@AllAppsDrawer
                            val movedOut = pinToDock(homeSettings, app, (apps + islandApps).map { it.pinId })
                            if (movedOut != null) {
                                val name = (apps + islandApps).firstOrNull { it.pinId == movedOut }?.label ?: movedOut
                                android.widget.Toast.makeText(activity, "Dock is full, so $name left the dock", android.widget.Toast.LENGTH_SHORT).show()
                            }
                            layoutRev++
                        },
                        onCreateFolder = { app ->
                            if (refuseIfLayoutLocked(homeSettings, activity)) return@AllAppsDrawer
                            createFolderFromApp(homeSettings, app)
                            layoutRev++
                        },
                        onAddToFolder = { app, folderId ->
                            if (refuseIfLayoutLocked(homeSettings, activity)) return@AllAppsDrawer
                            homeSettings.setWorkspace(
                                com.victorious.launch.core.launcher.WorkspacePages.addToFolder(
                                    homeSettings.launcherPreferences().workspace,
                                    folderId,
                                    app.pinId,
                                ),
                            )
                            layoutRev++
                        },
                        onClose = { overlay = Overlay.NONE },
                        island = island,
                        activity = activity,
                        onOpenIsland = { overlay = Overlay.ISLAND },
                        onOpenUrlTools = { activity.startActivity(UrlToolsActivity.intent(activity)) },
                        settings = homeSettings,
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
            Overlay.MY_MODULES ->
                OverlayScrim {
                    com.victorious.launch.mods.MyModulesScreen(
                        activity = activity,
                        onOpenMods = { overlay = Overlay.MODS },
                        onClose = { overlay = Overlay.NONE },
                    )
                }
            Overlay.MODS ->
                OverlayScrim {
                    ModsScreen(
                        settings = settings,
                        catalog = catalog,
                        activity = activity,
                        onClose = { overlay = Overlay.NONE },
                        onOpenMyModules = { overlay = Overlay.MY_MODULES },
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
    val prefs = settings.launcherPreferences()
    // A pinned Island app asks for the same unlock as the Island tab when that tab is locked.
    val locked = prefs.lockedPackages.contains(app.packageName) || (app.isWorkProfile && prefs.islandTabLocked)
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
            .background(
                Brush.verticalGradient(
                    listOf(colors.background.copy(alpha = 0.94f), colors.background.copy(alpha = 0.985f)),
                ),
            )
            // Taps on empty parts of a screen stay on that screen.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        // Every screen opened over home stops above the back, home and recents buttons (or the
        // gesture bar), and clear of side bars, a camera cutout in landscape and the keyboard. Screens
        // that already pad for these get nothing extra: the padding is consumed here.
        Box(Modifier.fillMaxSize().pageInsets()) { content() }
    }
}

/**
 * Live connection state for the Home Network chip, updated by a default-network callback while
 * Home is on screen.
 */
@Composable
private fun rememberHomeNetworkChip(): com.victorious.launch.core.status.HomeNetworkChipCopy {
    val context = androidx.compose.ui.platform.LocalContext.current
    var link by remember { mutableStateOf<com.victorious.launch.core.status.HomeLink?>(null) }
    androidx.compose.runtime.DisposableEffect(context) {
        val cm = com.victorious.launch.network.HomeLinkReader.manager(context)
        link = com.victorious.launch.network.HomeLinkReader.current(context)
        val callback =
            object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    link = com.victorious.launch.network.HomeLinkReader.current(context)
                }

                override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                    link = com.victorious.launch.network.HomeLinkReader.from(caps)
                }

                override fun onLost(network: android.net.Network) {
                    // Another network may already be the default; re-read instead of assuming offline.
                    link = com.victorious.launch.network.HomeLinkReader.current(context)
                }
            }
        val registered = cm != null && runCatching { cm.registerDefaultNetworkCallback(callback) }.isSuccess
        onDispose {
            if (registered) runCatching { cm?.unregisterNetworkCallback(callback) }
        }
    }
    return com.victorious.launch.core.status.HomeNetworkChip.of(link)
}

@Composable
private fun HomeHeader(
    tray: PublishedTray?,
    networkChip: com.victorious.launch.core.status.HomeNetworkChipCopy,
    controller: Pair<String, PillTone>?,
    /** Null while Island is hidden: no Island button. */
    onIsland: (() -> Unit)?,
    /** Null in Safe Mode: the optional panel is hidden. */
    onDev: (() -> Unit)?,
    onNetwork: (() -> Unit)?,
    onMods: (() -> Unit)?,
    onMyModules: () -> Unit = {},
    onHelp: () -> Unit,
    onSettings: () -> Unit,
) {
    val colors = LocalFleetColors.current
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
        // Only states worth a glance: a tile with no data stays out of the row.
        val pills = buildList {
            add(
                networkChip.text to
                    when (networkChip.tone) {
                        com.victorious.launch.core.status.HomeLinkTone.GOOD -> PillTone.GOOD
                        com.victorious.launch.core.status.HomeLinkTone.WARN -> PillTone.WARN
                        com.victorious.launch.core.status.HomeLinkTone.NEUTRAL -> PillTone.NEUTRAL
                    },
            )
            tray?.tiles.orEmpty()
                .filterNot { it.id == "network" || it.state == StatusTrayState.UNKNOWN }
                .forEach { add(tilePill(it)) }
            val nodes = tray?.pairedNodeCount ?: 0
            if (nodes > 0) add("$nodes paired" to PillTone.INFO)
            if (controller != null) add(controller)
        }
        // One row: status pills on the left, then the three screens used most and a More menu
        // for the rest, so the bar never shows a long strip of unlabelled icons.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(pills) { (text, tone) -> StatusPill(text, tone) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 8.dp)) {
                onNetwork?.let { ToolbarButton(Icons.Outlined.CellTower, "Network Monitor", it) }
                onIsland?.let { ToolbarButton(Icons.Outlined.WorkOutline, "Island", it) }
                ToolbarButton(Icons.Outlined.Settings, "Settings", onSettings)
                Box {
                    var more by remember { mutableStateOf(false) }
                    ToolbarButton(Icons.Outlined.MoreHoriz, "More") { more = true }
                    com.victorious.launch.ui.FitDropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                        onDev?.let { open -> MoreItem(Icons.Outlined.DeveloperMode, "Developer panel") { more = false; open() } }
                        onMods?.let { open -> MoreItem(Icons.Outlined.Extension, "Mods") { more = false; open() } }
                        MoreItem(Icons.Outlined.Inventory2, "My modules") { more = false; onMyModules() }
                        MoreItem(Icons.AutoMirrored.Outlined.HelpOutline, "Help") { more = false; onHelp() }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val colors = LocalFleetColors.current
    DropdownMenuItem(
        text = { Text(label, color = colors.onBackground) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = colors.primary) },
        onClick = onClick,
    )
}

@Composable
private fun ToolbarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val colors = LocalFleetColors.current
    // Same card look as Settings: solid dark square, thin accent edge, 44dp touch target.
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = colors.surface.copy(alpha = 0.92f),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.primary.copy(alpha = 0.18f)),
        modifier = Modifier.size(44.dp).semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = colors.onBackground, modifier = Modifier.size(20.dp))
        }
    }
}

private fun tilePill(tile: TrayTile): Pair<String, PillTone> {
    val label =
        when (tile.id) {
            "mesh" -> "Mesh"
            "vpn" -> "VPN"
            "browser" -> "Browser proxy"
            "sms" -> "VictorSMS"
            "network", "radio" -> "Network"
            else -> tile.id
        }
    val (state, tone) =
        when (tile.state) {
            StatusTrayState.OK -> (if (tile.freshness == Freshness.STALE) "stale" else "on") to (if (tile.freshness == Freshness.STALE) PillTone.WARN else PillTone.GOOD)
            StatusTrayState.DEGRADED -> "degraded" to PillTone.WARN
            StatusTrayState.DOWN -> "down" to PillTone.BAD
            StatusTrayState.UNKNOWN -> "no data" to PillTone.NEUTRAL
            StatusTrayState.OFF -> "off" to PillTone.NEUTRAL
        }
    return "$label $state" to tone
}

/** Safe Mode notice on Home, with a roll back to the last working layout and a way out. */
@Composable
private fun SafeStartupBanner(canRestore: Boolean, onRestore: () -> Unit, onExit: () -> Unit) {
    val colors = com.victorious.launch.theme.LocalFleetColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface.copy(alpha = 0.85f),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text("Safe Mode: Home had trouble starting, so Personal is shown and optional panels are hidden.", color = colors.onBackground, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (canRestore) {
                    androidx.compose.material3.TextButton(onClick = onRestore) { Text("Restore last working layout", color = colors.primary) }
                }
                androidx.compose.material3.TextButton(onClick = onExit) { Text("Exit Safe Mode", color = colors.primary) }
            }
        }
    }
}
