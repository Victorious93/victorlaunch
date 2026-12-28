package com.victorious.launch.settings

import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontWeight
import com.victorious.launch.core.settings.SettingsCatalog
import com.victorious.launch.core.settings.SettingsPage
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.GlassCard
import com.victorious.launch.ui.ScreenHeader
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.backup.BackupConflictPolicy
import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ConfigBackupDiff
import com.victorious.launch.core.backup.ImportReport
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.protocol.Protocol
import com.victorious.launch.core.protocol.TrustedPeers
import com.victorious.launch.island.IslandCommandReceiver
import com.victorious.launch.island.IslandManager
import com.victorious.launch.core.share.FleetShareCatalog
import com.victorious.launch.core.theme.FleetIconStyle
import com.victorious.launch.core.theme.FleetThemeMode
import com.victorious.launch.launcher.AppCatalog
import com.victorious.launch.launcher.IconPackManager
import com.victorious.launch.share.FleetSharePublisher
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.battery.BatteryAlerts
import com.victorious.launch.core.battery.BatteryAlert
import androidx.core.content.ContextCompat
import com.victorious.launch.ui.pageInsets
import kotlin.math.roundToInt
import com.victorious.launch.notify.NotificationBadgeStore
import com.victorious.launch.url.UrlToolsActivity
import com.victorious.launch.security.SigningCerts
import com.victorious.launch.shizuku.EmbeddedShizukuServer
import com.victorious.launch.shizuku.ShizukuStarters
import com.victorious.launch.shizuku.ShizukuStartupMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.victorious.launch.core.protocol.ControllerPairCheck
import com.victorious.launch.core.protocol.ControllerPairing
import com.victorious.launch.status.ControllerClient
import com.victorious.launch.status.plainReason

// Settings text follows the theme instead of fixed neon colours: actions in the accent colour,
// setting names in the main text colour, notes muted, warnings in the second accent.
private val Cyan: androidx.compose.ui.graphics.Color
    @Composable get() = LocalFleetColors.current.primary
private val Muted: androidx.compose.ui.graphics.Color
    @Composable get() = LocalFleetColors.current.muted
private val Magenta: androidx.compose.ui.graphics.Color
    @Composable get() = LocalFleetColors.current.secondary
private val Label: androidx.compose.ui.graphics.Color
    @Composable get() = LocalFleetColors.current.onBackground

@Composable
fun SettingsScreen(
    settings: AppSettings,
    catalog: AppCatalog,
    island: IslandManager,
    activity: Activity,
    onHelp: () -> Unit,
    onFleet: () -> Unit,
    onMods: () -> Unit,
    onNetwork: () -> Unit,
    onIsland: () -> Unit,
    onGestures: () -> Unit = {},
    onDockIcons: () -> Unit = {},
    onGitHub: () -> Unit = {},
    onDevice: () -> Unit = {},
    onThemeGallery: () -> Unit = {},
    onSetup: () -> Unit = {},
    /** Asks for biometrics (title, then what to do once it passes). Used to take a lock off. */
    unlock: (String, () -> Unit) -> Unit = { _, onOk -> onOk() },
    onClose: () -> Unit,
) {
    var external by remember { mutableStateOf(settings.isExternalControlEnabled()) }
    var controllerFull by remember { mutableStateOf(settings.isControllerFullControlEnabled()) }
    var shizukuOn by remember { mutableStateOf(settings.isShizukuEnabled()) }
    var confirmShizuku by remember { mutableStateOf(false) }
    var islandLocked by remember { mutableStateOf(settings.launcherPreferences().islandTabLocked) }
    var islandHidden by remember { mutableStateOf(settings.isIslandHidden()) }
    var note by remember { mutableStateOf<String?>(null) }
    var notifBadges by remember { mutableStateOf(settings.isNotificationBadgesEnabled()) }
    var glanceOn by remember { mutableStateOf(settings.isGlanceEnabled()) }
    var glanceCalendar by remember { mutableStateOf(settings.isGlanceCalendarEnabled()) }
    var askCalendar by remember { mutableStateOf(false) }
    val calendarPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            settings.setGlanceCalendarEnabled(ok)
            glanceCalendar = ok
            note = if (ok) "Next event will show in At a Glance" else "Calendar access was not allowed, so no events are shown."
        }
    var searchCalc by remember { mutableStateOf(settings.isSearchCalculatorEnabled()) }
    var searchWeb by remember { mutableStateOf(settings.isSearchWebFallbackEnabled()) }
    var lockQuery by remember { mutableStateOf("") }
    var hiddenApps by remember { mutableStateOf(settings.launcherPreferences().hiddenPackages.toSet()) }
    var lockedApps by remember { mutableStateOf(settings.launcherPreferences().lockedPackages.toSet()) }
    var searchShortcuts by remember { mutableStateOf(settings.isSearchShortcutsEnabled()) }
    var rankByUse by remember { mutableStateOf(settings.isRankByUseEnabled()) }
    var searchSettingsPages by remember { mutableStateOf(settings.isSearchSettingsEnabled()) }
    var myShortcuts by remember { mutableStateOf(settings.customShortcuts()) }
    var newShortcutName by remember { mutableStateOf("") }
    var newShortcutLink by remember { mutableStateOf("") }
    var searchEngine by remember { mutableStateOf(settings.webSearchEngine()) }
    var customTemplate by remember { mutableStateOf(settings.customSearchTemplate().orEmpty()) }
    var searchContacts by remember { mutableStateOf(settings.isSearchContactsEnabled()) }
    var askContacts by remember { mutableStateOf(false) }
    val contactsPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            settings.setSearchContactsEnabled(ok)
            searchContacts = ok
            note = if (ok) "Contacts in search on" else "Contacts access was not allowed, so contacts stay out of search."
        }
    var listenerGranted by remember { mutableStateOf(NotificationBadgeStore.isListenerGranted(activity)) }
    // Hub navigation: null is the hub; a page shows only its sections; text in search shows matches from every page.
    var page by remember { mutableStateOf(SettingsNav.lastPage) }
    var query by remember { mutableStateOf("") }
    var isDefaultHome by remember { mutableStateOf(isDefaultHome(activity)) }
    fun openPage(next: SettingsPage?) {
        page = next
        SettingsNav.lastPage = next
    }
    fun close() {
        SettingsNav.lastPage = null
        onClose()
    }
    BackHandler {
        when {
            query.isNotEmpty() -> query = ""
            page != null -> openPage(null)
            else -> close()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerGranted = NotificationBadgeStore.isListenerGranted(activity)
                isDefaultHome = isDefaultHome(activity)
                if (settings.isNotificationBadgesEnabled() && listenerGranted) {
                    NotificationBadgeStore.requestRebind(activity)
                } else if (!settings.isNotificationBadgesEnabled()) {
                    NotificationBadgeStore.clear()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var pendingImport by remember { mutableStateOf<ImportReport?>(null) }
    // True while the pending import is a restore from an automatic backup.
    var pendingRestore by remember { mutableStateOf(false) }
    var showAutoBackups by remember { mutableStateOf(false) }
    val createDocument =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            try {
                val json = ConfigBackupCodec.exportJson(settings.backupPreferences())
                activity.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: run {
                    note = "Could not write file"
                    return@rememberLauncherForActivityResult
                }
                note = "Exported launcher preferences"
            } catch (e: Exception) {
                note = e.message ?: "export failed"
            }
        }
    val openDocument =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            try {
                val text = activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: run {
                        note = "Could not read file"
                        return@rememberLauncherForActivityResult
                    }
                pendingRestore = false
                pendingImport =
                    ConfigBackupCodec.import(
                        live = settings.backupPreferences(),
                        incomingJson = text,
                        dryRun = true,
                        policy = BackupConflictPolicy.SKIP,
                        confirmed = false,
                    )
                note = "Dry-run complete. Confirm to apply."
            } catch (e: Exception) {
                note = e.message ?: "import failed"
            }
        }

    // The hub keeps its own scroll position, so Back from a page lands where you were. Each page gets a
    // fresh one and opens at its top. Before 2026-12-24 one scroll position was shared, so a page
    // opened from low on the hub showed part-way down, with its first section out of view.
    val hubScroll = rememberScrollState()
    val pageScroll = remember(page) { ScrollState(0) }
    CompositionLocalProvider(LocalSettingsView provides SettingsView(page, query)) {
    Column(
        Modifier
            .fillMaxSize()
            .pageInsets()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(if (page == null) hubScroll else pageScroll),
    ) {
        val currentPage = page
        if (currentPage == null) {
            SettingsHubHeader(query = query, onQuery = { query = it }, onClose = { close() })
            if (query.isBlank()) {
                SettingsHub(
                    isDefaultHome = isDefaultHome,
                    onMakeDefault = { activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) },
                    onOpen = { openPage(it) },
                )
            } else if (SettingsCatalog.SECTIONS.none { SettingsCatalog.matches(it, query) }) {
                Text("Nothing matches \"$query\".", color = LocalFleetColors.current.muted, modifier = Modifier.padding(top = 16.dp))
            }
        } else {
            SettingsPageHeader(currentPage, onBack = { openPage(null) })
        }
        Section("Fleet theme") {
            Text(
                "Your theme is shared with the other fleet apps, so they match VictorLaunch. Only fleet apps signed with a pinned key can read it.",
                color = Muted,
                fontSize = 13.sp,
            )
            Text("Mode: ${settings.themeMode().name}", color = Cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            TextButton(onClick = onThemeGallery) { Text("Theme gallery…", color = Cyan) }
            ThemeChoice("Neon ring (charcoal / cyan / magenta)", settings.themeMode() == FleetThemeMode.NEON_RING) {
                settings.setThemeMode(FleetThemeMode.NEON_RING)
                note = "Theme: neon ring"
            }
            ThemeChoice("Neon fleet palette", settings.themeMode() == FleetThemeMode.NEON_FLEET) {
                settings.setThemeMode(FleetThemeMode.NEON_FLEET)
                note = "Theme: neon fleet"
            }
            ThemeChoice("Dark", settings.themeMode() == FleetThemeMode.DARK) {
                settings.setThemeMode(FleetThemeMode.DARK)
                note = "Theme: dark"
            }
            ThemeChoice("Light", settings.themeMode() == FleetThemeMode.LIGHT) {
                settings.setThemeMode(FleetThemeMode.LIGHT)
                note = "Theme: light"
            }
            ThemeChoice("Material You accent", settings.themeMode() == FleetThemeMode.MATERIAL_YOU) {
                settings.setThemeMode(FleetThemeMode.MATERIAL_YOU)
                note = "Theme: Material You (falls back to neon below Android 12)"
            }
            ThemeScheduleRows(settings) { note = it }
            Text("App icons: ${settings.iconStyle().name}", color = Cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            ThemeChoice("System icons", settings.iconStyle() == FleetIconStyle.SYSTEM) {
                settings.setIconStyle(FleetIconStyle.SYSTEM)
                note = "Icons: system"
            }
            ThemeChoice("Monochrome / themed", settings.iconStyle() == FleetIconStyle.MONOCHROME) {
                settings.setIconStyle(FleetIconStyle.MONOCHROME)
                note = "Icons: monochrome"
            }
            ThemeChoice("Tinted with accent", settings.iconStyle() == FleetIconStyle.TINTED) {
                settings.setIconStyle(FleetIconStyle.TINTED)
                note = "Icons: tinted"
            }
            ThemeChoice("Icon pack", settings.iconStyle() == FleetIconStyle.ICON_PACK) {
                settings.setIconStyle(FleetIconStyle.ICON_PACK)
                note = "Icons: icon pack"
            }
        }
        Section("At a Glance") {
            Text(
                "A strip at the top of the first home page: the date, your next alarm and next calendar event when they are within 12 hours, and battery when charging or low. Tap a line to open the calendar, clock or battery screen. The calendar line is off until you turn it on and allow Calendar; nothing is stored.",
                color = Muted,
                fontSize = 13.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Show At a Glance", color = Label, modifier = Modifier.weight(1f))
                Switch(checked = glanceOn, onCheckedChange = { glanceOn = it; settings.setGlanceEnabled(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Next calendar event", color = Label, modifier = Modifier.weight(1f))
                Switch(
                    checked = glanceCalendar,
                    onCheckedChange = { on ->
                        if (!on) {
                            settings.setGlanceCalendarEnabled(false)
                            glanceCalendar = false
                        } else if (com.victorious.launch.glance.GlanceSource.calendarGranted(activity)) {
                            settings.setGlanceCalendarEnabled(true)
                            glanceCalendar = true
                        } else {
                            askCalendar = true
                        }
                    },
                )
            }
        }
        Section("Home (Lawnchair lineage)") {
            Text(
                "Home gestures, the dock, icon look and icon packs (ADW, GO and Nova packs work).",
                color = Muted,
                fontSize = 13.sp,
            )
            TextButton(onClick = onGestures) { Text("Home gestures…", color = Cyan) }
            TextButton(onClick = onDockIcons) { Text("Dock & icons…", color = Cyan) }
            val packs = remember { IconPackManager(activity.packageManager).installedPacks() }
            val selected = settings.iconPackPackage()
            Text(
                if (selected == null) "Icon pack: system icons" else "Icon pack: $selected",
                color = Cyan,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
            TextButton(
                onClick = {
                    settings.setIconPackPackage(null)
                    note = "Using system icons"
                },
            ) { Text("System icons", color = Muted) }
            packs.forEach { pack ->
                TextButton(
                    onClick = {
                        settings.setIconPackPackage(pack.packageName)
                        note = "Icon pack ${pack.label}"
                    },
                ) { Text(pack.label, color = Cyan) }
            }
            if (packs.isEmpty()) {
                Text("No ADW/GO/Nova icon packs installed.", color = Muted, fontSize = 12.sp)
            }
        }
        Section("Setup guide") {
            Text(
                "Walks through the Android settings VictorLaunch uses: Home app, notification and usage access, app installs, screen lock, DroidCommand AI, Island, Shizuku and accessibility. Each step opens the right screen.",
                color = Muted,
                fontSize = 13.sp,
            )
            Button(onClick = onSetup, modifier = Modifier.padding(top = 8.dp)) { Text("Open setup guide") }
        }
        Section("Default launcher") {
            Text(
                "VictorLaunch must be the Home app to show the workspace, dock and status tray.",
                color = Muted,
                fontSize = 13.sp,
            )
            Button(
                onClick = {
                    activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Open default-home settings") }
        }
        Section("Pair controller") {
            val pairScope = rememberCoroutineScope()
            var pairRev by remember { mutableIntStateOf(0) }
            var pairNote by remember { mutableStateOf<String?>(null) }
            var linkNote by remember { mutableStateOf<String?>(null) }
            var checking by remember { mutableStateOf(false) }
            var confirmKey by remember { mutableStateOf<String?>(null) }
            val pairClient = remember { ControllerClient(activity, settings) }
            val pairCheck =
                remember(pairRev) {
                    ControllerPairing.check(
                        installed = pairClient.controllerInstalled(),
                        seenCerts = SigningCerts.forPackage(activity.packageManager, Protocol.CONTROLLER_PACKAGE),
                        extraPairing = settings.extraPairings().firstOrNull(),
                    )
                }
            val seenKey =
                when (pairCheck) {
                    is ControllerPairCheck.Pinned -> pairCheck.seen
                    is ControllerPairCheck.PairedOnDevice -> pairCheck.seen
                    is ControllerPairCheck.Unpinned -> pairCheck.seen
                    else -> null
                }
            Text(
                ControllerPairing.describe(pairCheck),
                color = if (pairCheck is ControllerPairCheck.Pinned || pairCheck is ControllerPairCheck.PairedOnDevice) Cyan else Magenta,
                fontSize = 14.sp,
            )
            Text(
                buildString {
                    append("Pinned key for ${TrustedPeers.CONTROLLER_PACKAGE} (debug):\n${TrustedPeers.CONTROLLER_DEBUG_CERT_SHA256}\n")
                    append("Installed DroidCommand AI key:\n${seenKey ?: "none"}\n")
                    append("Release key: not set yet, so release builds are not trusted.")
                    settings.pairedController()?.let { append("\nPaired on this phone:\n${it.certSha256}") }
                },
                color = Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
            Button(
                onClick = {
                    when (val check = pairCheck) {
                        ControllerPairCheck.NotInstalled -> pairNote = "Install DroidCommand AI first (Fleet apps → Install / Update)."
                        is ControllerPairCheck.UnreadableSigner -> pairNote = ControllerPairing.describe(check)
                        is ControllerPairCheck.Pinned -> pairNote = "Nothing to pair: the installed DroidCommand AI already has the pinned key."
                        is ControllerPairCheck.PairedOnDevice -> pairNote = "Already paired with this key."
                        is ControllerPairCheck.Unpinned -> confirmKey = check.seen
                    }
                    pairRev++
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Pair DroidCommand AI") }
            OutlinedButton(
                enabled = !checking,
                onClick = {
                    checking = true
                    linkNote = "Checking…"
                    pairScope.launch {
                        linkNote = runCatching { pairClient.pullSnapshots().plainReason() }
                            .getOrElse { "Check failed (${it.message ?: it.javaClass.simpleName})." }
                        checking = false
                    }
                },
                modifier = Modifier.padding(top = 4.dp),
            ) { Text("Check connection") }
            pairNote?.let { Text(it, color = LocalFleetColors.current.secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
            linkNote?.let { Text(it, color = LocalFleetColors.current.secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
            if (settings.pairedController() != null) {
                TextButton(onClick = {
                    settings.unpairController()
                    pairNote = "Pairing cleared."
                    pairRev++
                }) { Text("Clear pairing", color = Magenta) }
            }
            confirmKey?.let { key ->
                AlertDialog(
                    onDismissRequest = { confirmKey = null },
                    title = { Text("Trust this DroidCommand AI?") },
                    text = {
                        Text(
                            "Its signing key isn't the pinned one. Trust it only if you installed this build yourself, " +
                                "because any app can call itself DroidCommand AI.\n\nInstalled key:\n$key\n\nPinned key:\n" +
                                "${TrustedPeers.CONTROLLER_DEBUG_CERT_SHA256}\n\nA paired key can share status. Its action requests still follow " +
                                "the Allow other peers switch, and it never gets full control. Clear pairing undoes this.",
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            settings.pairController(Protocol.CONTROLLER_PACKAGE, key)
                            confirmKey = null
                            pairNote = "Paired. VictorLaunch now trusts this key."
                            pairRev++
                        }) { Text("Trust this key") }
                    },
                    dismissButton = { TextButton(onClick = { confirmKey = null }) { Text("Cancel") } },
                )
            }
        }
        Section("DroidCommand AI full control") {
            Text(
                "When DroidCommand AI wants to open an app, change your home screen or open a panel, VictorLaunch asks you on the phone first. Its test signing key is public, so another app could be signed to look like it. Turn this on only if you want it to skip the question. Other apps never get this, and a backup import can't turn it on.",
                color = Muted,
                fontSize = 13.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Always allow without asking", color = Label, modifier = Modifier.weight(1f))
                Switch(
                    checked = controllerFull,
                    onCheckedChange = {
                        controllerFull = it
                        settings.setControllerFullControlEnabled(it)
                    },
                )
            }
            val auditLines =
                remember(note, controllerFull, external) {
                    VictorLaunchApp.instance.actionAudit.snapshot().takeLast(5)
                }
            if (auditLines.isNotEmpty()) {
                Text("Recent remote actions", color = Magenta, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                auditLines.forEach { event ->
                    Text(
                        "${event.op} ${if (event.ok) "ok" else event.detail} ← ${event.sourceNodeRef}",
                        color = Muted,
                        fontSize = 11.sp,
                    )
                }
            }
        }
        Section("External control (other peers)") {
            Text(
                "Off by default. When off, app.launch, layout.set and panel.open from non-controller peers are refused. layout.set still needs on-device confirmation even when this is on. A backup import never turns this on.",
                color = Muted,
                fontSize = 13.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Allow other peers", color = Label, modifier = Modifier.weight(1f))
                Switch(
                    checked = external,
                    onCheckedChange = {
                        external = it
                        settings.setExternalControlEnabled(it)
                    },
                )
            }
        }
        Section("Low battery alert") {
            BatteryAlertRows(settings, activity) { note = it }
        }
        Section("Shizuku (elevated, optional)") {
            Text(
                "Off by default. When you turn this on, VictorLaunch may use a Shizuku binder (stock Shizuku app today; built-in server later) for freeze/hide, usage-access grant, Island ops without being device owner, and force-stop. That is ADB-level or root-level access. Only enable it if you trust this phone and this APK.",
                color = Muted,
                fontSize = 13.sp,
            )
            val snap = remember(shizukuOn, note) { VictorLaunchApp.instance.shizuku.snapshot() }
            Text(
                when {
                    !shizukuOn -> "Status: disabled"
                    !snap.binderAlive -> "Status: waiting for Shizuku binder"
                    !snap.permissionGranted -> "Status: binder up, permission not granted"
                    else -> "Status: ready (uid ${snap.uid})"
                },
                color = Cyan,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Enable Shizuku", color = Label, modifier = Modifier.weight(1f))
                Switch(
                    checked = shizukuOn,
                    onCheckedChange = { on ->
                        if (on) {
                            confirmShizuku = true
                        } else {
                            shizukuOn = false
                            settings.setShizukuEnabled(false)
                            VictorLaunchApp.instance.privileged.unbind()
                        }
                    },
                )
            }
            OutlinedButton(
                onClick = {
                    VictorLaunchApp.instance.shizuku.requestPermission()
                    note = "Requested Shizuku permission"
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Grant Shizuku permission") }
            Text("Start the server", color = Magenta, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
            Text(ShizukuStarters.modeHelp(ShizukuStartupMode.WIRELESS_DEBUG), color = Muted, fontSize = 12.sp)
            TextButton(
                onClick = {
                    val embedded = EmbeddedShizukuServer.start(ShizukuStartupMode.WIRELESS_DEBUG)
                    try {
                        activity.startActivity(ShizukuStarters.wirelessDebuggingIntent())
                        note = embedded.detail
                    } catch (_: Exception) {
                        activity.startActivity(ShizukuStarters.developerSettingsIntent())
                        note = embedded.detail
                    }
                },
            ) { Text("Open wireless debugging", color = Cyan) }
            Text(ShizukuStarters.modeHelp(ShizukuStartupMode.ADB_COMMAND), color = Muted, fontSize = 12.sp)
            Text(ShizukuStarters.modeHelp(ShizukuStartupMode.ROOT), color = Muted, fontSize = 12.sp)
            val stock = ShizukuStarters.stockManagerIntent(activity)
            if (stock != null) {
                TextButton(onClick = { activity.startActivity(stock) }) { Text("Open stock Shizuku", color = Cyan) }
            } else {
                Text("Stock Shizuku is not installed. Install it, or wait for the embedded server.", color = Muted, fontSize = 12.sp)
            }
        }
        Section("Island") {
            Text(
                if (island.hasWorkProfile()) {
                    "Work profile present. Pause, resume, clone, freeze, offline and lockdown prefer Shizuku when you enabled it, then DevicePolicyManager. Wipe never runs without an in-app confirm. Inspired by Island/Insular; no third-party Island source is bundled."
                } else {
                    "Create a managed work profile. VictorLaunch becomes the profile owner of that profile."
                },
                color = Muted,
                fontSize = 13.sp,
            )
            Button(onClick = onIsland, modifier = Modifier.padding(top = 8.dp)) { Text("Open Island screen") }
            Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Lock Island tab", color = Label, modifier = Modifier.weight(1f))
                Switch(
                    checked = islandLocked,
                    onCheckedChange = { on ->
                        val apply: () -> Unit = {
                            islandLocked = on
                            settings.setIslandTabLocked(on)
                        }
                        // Turning a lock off asks for biometrics, or anyone holding the phone could.
                        if (on) apply() else unlock("Turn off the Island tab lock", apply)
                    },
                )
            }
            Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Hide Island", color = Label, modifier = Modifier.weight(1f))
                Switch(
                    checked = islandHidden,
                    onCheckedChange = { on ->
                        val apply: () -> Unit = {
                            islandHidden = on
                            settings.setIslandHidden(on)
                            if (on && island.hasWorkProfile()) {
                                note = if (island.pauseWorkProfile()) "Island is hidden and paused." else "Island is hidden. Pause it here to stop its apps."
                            }
                        }
                        // Showing Island again asks for biometrics, or anyone holding the phone could.
                        if (on) apply() else unlock("Show Island again", apply)
                    },
                )
            }
            Text(
                "Pauses Island and hides its tab, its button and its apps from the home screen, dock, drawer and search. " +
                    "This screen still shows Island, and so do Android's own Settings and its work-apps switch.",
                color = Muted,
                fontSize = 12.sp,
            )
            if (!island.hasWorkProfile()) {
                Button(onClick = { activity.startActivity(island.provisionIntent()) }) {
                    Text("Create work profile")
                }
                OutlinedButton(
                    onClick = {
                        note = VictorLaunchApp.instance.privileged.createManagedProfile("Island").detail
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text("Create Island via Shizuku (no device owner)") }
            } else {
                OutlinedButton(onClick = { island.pauseWorkProfile() }) { Text("Pause Island") }
                OutlinedButton(onClick = { island.resumeWorkProfile() }) { Text("Resume Island") }
            }
            Text(
                "To remove the work profile: Settings → Accounts (or Users) → Work → Remove work profile. If this copy is the profile owner, you can also wipe the profile from the Island screen.",
                color = Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Section("Guest mode") {
            var guestPick by remember { mutableStateOf(settings.guestMode().allowed.toSet()) }
            var guestQuery by remember { mutableStateOf("") }
            Text(
                "Hand the phone over with only the apps you pick on the home screen. The drawer, Settings, editing, widgets, gestures and the fleet tray stay closed until you tap Leave and use your fingerprint or PIN. It is not a separate Android user: allowed apps keep their own data, and notifications still show.",
                color = Muted,
                fontSize = 13.sp,
            )
            androidx.compose.material3.OutlinedTextField(
                value = guestQuery,
                onValueChange = { guestQuery = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                singleLine = true,
                label = { Text("Find an app") },
            )
            val guestRows =
                remember(guestQuery) {
                    val all = catalog.personal().distinctBy { it.packageName }
                    if (guestQuery.isBlank()) all
                    else all.filter { it.label.contains(guestQuery, ignoreCase = true) }
                }
            guestRows.take(if (guestQuery.isBlank()) 80 else 40).forEach { app ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(
                        checked = app.packageName in guestPick,
                        onCheckedChange = { on ->
                            guestPick =
                                if (on) (guestPick + app.packageName).take(com.victorious.launch.core.guest.GuestMode.MAX_APPS).toSet()
                                else guestPick - app.packageName
                        },
                    )
                    Text(app.label, color = Cyan, fontSize = 14.sp)
                }
            }
            Text("${guestPick.size} picked", color = Muted, fontSize = 12.sp)
            Button(
                onClick = {
                    val hasLock =
                        androidx.biometric.BiometricManager.from(activity).canAuthenticate(
                            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                        ) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
                    val ordered = catalog.personal().map { it.packageName }.distinct().filter { it in guestPick }
                    val problem = com.victorious.launch.core.guest.GuestMode.startProblem(ordered, hasLock)
                    if (problem != null) {
                        note = problem
                    } else {
                        com.victorious.launch.launcher.GuestModeStore.set(settings, com.victorious.launch.core.guest.GuestMode(true, ordered))
                        close()
                    }
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Start guest mode") }
        }
        Section("Lockdown") {
            Text(
                "Hide keeps an app out of the drawer and home search; it stays installed and runs as usual. Lock asks for your fingerprint or PIN before it opens. Freeze, disable and Island actions are under ⋮ and need Shizuku or a work profile.",
                color = Muted,
                fontSize = 13.sp,
            )
            androidx.compose.material3.OutlinedTextField(
                value = lockQuery,
                onValueChange = { lockQuery = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                singleLine = true,
                label = { Text("Find an app") },
            )
            val lockRows =
                remember(lockQuery, hiddenApps, lockedApps) {
                    com.victorious.launch.core.launcher.LockdownList.rows(
                        catalog.personal().map { com.victorious.launch.core.launcher.SearchableApp(it.packageName, it.label, it.component) },
                        hiddenApps,
                        lockedApps,
                        lockQuery,
                    )
                }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text("App", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("Hide", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
                Text("Lock", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(end = 40.dp))
            }
            lockRows.forEach { row ->
                var rowMenu by remember(row.packageName) { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(row.label, color = Cyan, fontSize = 13.sp, maxLines = 1)
                        if (row.missing) Text("Not launchable now (disabled or removed)", color = Muted, fontSize = 11.sp)
                    }
                    Switch(checked = row.hidden, onCheckedChange = {
                        hiddenApps = com.victorious.launch.core.launcher.LockdownList.toggle(hiddenApps, row.packageName)
                        settings.setHidden(hiddenApps)
                        note = if (row.packageName in hiddenApps) "${row.label} is hidden from the drawer" else "${row.label} shows in the drawer again"
                    })
                    Switch(checked = row.locked, onCheckedChange = {
                        val apply: () -> Unit = {
                            lockedApps = com.victorious.launch.core.launcher.LockdownList.toggle(lockedApps, row.packageName)
                            settings.setLocked(lockedApps)
                            note = if (row.packageName in lockedApps) "${row.label} now asks for your fingerprint or PIN" else "${row.label} opens without a check"
                        }
                        // Taking a lock off asks for biometrics first; adding one doesn't.
                        if (row.locked) unlock("Unlock ${row.label}", apply) else apply()
                    }, modifier = Modifier.padding(start = 8.dp))
                    Box {
                        TextButton(onClick = { rowMenu = true }) { Text("⋮", color = Muted) }
                        androidx.compose.material3.DropdownMenu(expanded = rowMenu, onDismissRequest = { rowMenu = false }) {
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Freeze (Shizuku)") }, onClick = {
                                rowMenu = false
                                note = VictorLaunchApp.instance.privileged.freeze(row.packageName, true).detail
                            })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Unfreeze (Shizuku)") }, onClick = {
                                rowMenu = false
                                note = VictorLaunchApp.instance.privileged.freeze(row.packageName, false).detail
                            })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Disable app system-wide (Shizuku)") }, onClick = {
                                rowMenu = false
                                note = VictorLaunchApp.instance.privileged.hide(row.packageName, true).detail
                            })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Enable app again (Shizuku)") }, onClick = {
                                rowMenu = false
                                note = VictorLaunchApp.instance.privileged.hide(row.packageName, false).detail
                            })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Force stop (Shizuku)") }, onClick = {
                                rowMenu = false
                                note = VictorLaunchApp.instance.privileged.forceStop(row.packageName).detail
                            })
                            if (island.hasWorkProfile() && !row.missing) {
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Clone to Island") }, onClick = {
                                    rowMenu = false
                                    note = if (island.sendCommand(IslandCommandReceiver.CMD_CLONE, row.packageName)) "Clone requested for ${row.label}" else com.victorious.launch.core.island.IslandOwnership.LEAVE_ALONE
                                })
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Freeze in Island") }, onClick = {
                                    rowMenu = false
                                    note = if (island.sendCommand(IslandCommandReceiver.CMD_FREEZE, row.packageName)) "Island freeze requested for ${row.label}" else com.victorious.launch.core.island.IslandOwnership.LEAVE_ALONE
                                })
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Thaw in Island") }, onClick = {
                                    rowMenu = false
                                    note = if (island.sendCommand(IslandCommandReceiver.CMD_UNFREEZE, row.packageName)) "Island unfreeze requested for ${row.label}" else com.victorious.launch.core.island.IslandOwnership.LEAVE_ALONE
                                })
                            }
                        }
                    }
                }
            }
            if (lockRows.size >= com.victorious.launch.core.launcher.LockdownList.DEFAULT_LIMIT) {
                Text("Showing the first ${lockRows.size}. Type a name to find others.", color = Muted, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = {
                    note = VictorLaunchApp.instance.privileged.grantUsageAccess(activity.packageName).detail
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Grant usage access to VictorLaunch (Shizuku)") }
        }
        Section("Search") {
            Text(
                "Drawer search can also do math (\"2*(3+4)\", \"sqrt(81)\") and convert units (\"5 km to mi\", \"70 f to c\"). Both run on the phone. The \"Search the web\" row sends your words to the engine below only when you tap it.",
                color = Muted,
                fontSize = 13.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Calculator and unit converter", color = Label, modifier = Modifier.weight(1f))
                Switch(checked = searchCalc, onCheckedChange = { searchCalc = it; settings.setSearchCalculatorEnabled(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("App shortcuts (playlists, chats, places)", color = Label, modifier = Modifier.weight(1f))
                Switch(checked = searchShortcuts, onCheckedChange = { searchShortcuts = it; settings.setSearchShortcutsEnabled(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Rank by what you open", color = Label, modifier = Modifier.weight(1f))
                Switch(checked = rankByUse, onCheckedChange = { rankByUse = it; settings.setRankByUseEnabled(it) })
            }
            Text(
                "Apps you open often rise to the top of matching results. Counts fade over a few weeks, stay on this phone, and are cleared when you turn this off.",
                color = Muted,
                fontSize = 12.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Phone settings pages (wifi, dnd, dev)", color = Label, modifier = Modifier.weight(1f))
                Switch(checked = searchSettingsPages, onCheckedChange = { searchSettingsPages = it; settings.setSearchSettingsEnabled(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Search the web row", color = Label, modifier = Modifier.weight(1f))
                Switch(checked = searchWeb, onCheckedChange = { searchWeb = it; settings.setSearchWebFallbackEnabled(it) })
            }
            Text("Web search engine", color = Cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            com.victorious.launch.core.search.WebSearchEngine.entries.forEach { e ->
                ThemeChoice(e.title, searchEngine == e) {
                    searchEngine = e
                    settings.setWebSearchEngine(e)
                }
            }
            if (searchEngine == com.victorious.launch.core.search.WebSearchEngine.CUSTOM) {
                androidx.compose.material3.OutlinedTextField(
                    value = customTemplate,
                    onValueChange = {
                        customTemplate = it
                        settings.setCustomSearchTemplate(it)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("https:// address with %s for your words") },
                )
                val ok = com.victorious.launch.core.search.WebSearch.isValidTemplate(customTemplate)
                Text(
                    if (ok) "Looks good." else "Needs https://, a host name, and one %s. Until then the phone's search app is used.",
                    color = if (ok) Cyan else Muted,
                    fontSize = 12.sp,
                )
            }
            Text("Your shortcuts", color = Cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
            Text(
                "Type a shortcut's name in the drawer to open its link. Put %s in a link to search it: \"yt\" with https://m.youtube.com/results?search_query=%s makes \"yt cats\" work.",
                color = Muted,
                fontSize = 12.sp,
            )
            myShortcuts.forEach { sc ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${sc.name}  ${sc.link}", color = Cyan, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = {
                        myShortcuts = com.victorious.launch.core.search.CustomShortcuts.remove(myShortcuts, sc.name)
                        settings.setCustomShortcuts(myShortcuts)
                    }) { Text("Remove", color = Muted, fontSize = 12.sp) }
                }
            }
            androidx.compose.material3.OutlinedTextField(
                value = newShortcutName,
                onValueChange = { newShortcutName = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Name, like yt") },
            )
            androidx.compose.material3.OutlinedTextField(
                value = newShortcutLink,
                onValueChange = { newShortcutLink = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Link: https://, mailto:, tel:, geo: or market://") },
            )
            val shortcutProblem =
                if (newShortcutName.isBlank() && newShortcutLink.isBlank()) null
                else com.victorious.launch.core.search.CustomShortcuts.problem(newShortcutName, newShortcutLink)
            if (shortcutProblem != null) Text(shortcutProblem, color = Muted, fontSize = 12.sp)
            androidx.compose.material3.TextButton(
                enabled = newShortcutName.isNotBlank() && newShortcutLink.isNotBlank() && shortcutProblem == null,
                onClick = {
                    myShortcuts =
                        com.victorious.launch.core.search.CustomShortcuts.upsert(
                            myShortcuts,
                            com.victorious.launch.core.search.CustomShortcut(newShortcutName, newShortcutLink),
                        )
                    settings.setCustomShortcuts(myShortcuts)
                    newShortcutName = ""
                    newShortcutLink = ""
                },
            ) { Text("Add shortcut", color = Cyan) }
        }
        Section("Notification badges") {
            Text(
                "Off by default. When you turn this on and grant notification-listener access in system Settings, VictorLaunch can show dots on app icons and a short preview in the long-press menu (Launcher3-style). Notification content stays in memory only — it is never logged and never included in config.export. Backup import cannot turn this on.",
                color = Muted,
                fontSize = 13.sp,
            )
            Text(
                if (listenerGranted) "System notification access: granted" else "System notification access: not granted",
                color = if (listenerGranted) Cyan else Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Show badges and previews", color = Label, modifier = Modifier.weight(1f))
                Switch(
                    checked = notifBadges,
                    onCheckedChange = { on ->
                        if (on) {
                            settings.setNotificationBadgesEnabled(true)
                            notifBadges = true
                            if (!NotificationBadgeStore.isListenerGranted(activity)) {
                                openNotificationListenerSettings(activity)
                                note = "Turn on VictorLaunch in Notification access, then return."
                            } else {
                                NotificationBadgeStore.requestRebind(activity)
                                note = "Notification badges on"
                            }
                        } else {
                            settings.setNotificationBadgesEnabled(false)
                            notifBadges = false
                            NotificationBadgeStore.clear()
                            note = "Notification badges off. You can also revoke access in system Settings."
                        }
                    },
                )
            }
            OutlinedButton(
                onClick = { openNotificationListenerSettings(activity) },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Open notification access settings") }
        }
        Section("Contacts in search") {
            Text(
                "Off by default. When on, drawer search also lists up to three matching contacts by name or number, with Call and Text buttons that open your dialer or messaging app with the number filled in. VictorLaunch never dials or sends anything itself. Contacts are read from the phone for each search, kept in memory only, never logged and never included in a backup or config.export.",
                color = Muted,
                fontSize = 13.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Show contacts in search", color = Label, modifier = Modifier.weight(1f))
                Switch(
                    checked = searchContacts,
                    onCheckedChange = { on ->
                        if (!on) {
                            settings.setSearchContactsEnabled(false)
                            searchContacts = false
                            note = "Contacts in search off. You can also revoke Contacts in App info."
                        } else if (com.victorious.launch.search.ContactsSource.isGranted(activity)) {
                            settings.setSearchContactsEnabled(true)
                            searchContacts = true
                        } else {
                            askContacts = true
                        }
                    },
                )
            }
        }
        Section("Backup") {
            Text(
                "VictorLaunch can export its own launcher preferences (dock, workspace, hidden/locked apps). It never holds the fleet wrapping key. Ask the controller to build or restore a fleet bundle.",
                color = Muted,
                fontSize = 13.sp,
            )
            OutlinedButton(
                onClick = { createDocument.launch("victorlaunch-config.json") },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Export to file…") }
            OutlinedButton(
                onClick = {
                    val json = ConfigBackupCodec.exportJson(settings.backupPreferences())
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_TEXT, json)
                        putExtra(Intent.EXTRA_TITLE, "victorlaunch-config.json")
                    }
                    activity.startActivity(Intent.createChooser(send, "Export launcher preferences"))
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Share export…") }
            OutlinedButton(
                onClick = { openDocument.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Import (preview diff, then confirm)") }
            OutlinedButton(
                onClick = { showAutoBackups = !showAutoBackups },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text(if (showAutoBackups) "Hide automatic backups" else "Restore an automatic backup…") }
            if (showAutoBackups) {
                val entries = remember(showAutoBackups, pendingImport) { com.victorious.launch.backup.AutoBackupStore.list(activity) }
                if (entries.isEmpty()) {
                    Text("No automatic backups yet. One is made each day and before every import.", color = Muted, fontSize = 12.sp)
                }
                entries.forEach { e ->
                    val whenText =
                        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                            .format(java.util.Date(e.atMs))
                    TextButton(onClick = {
                        val text = com.victorious.launch.backup.AutoBackupStore.read(activity, e)
                        if (text == null) {
                            note = "That backup can't be read"
                        } else {
                            try {
                                pendingRestore = true
                                pendingImport =
                                    ConfigBackupCodec.import(
                                        live = settings.backupPreferences(),
                                        incomingJson = text,
                                        dryRun = true,
                                        policy = BackupConflictPolicy.OVERWRITE,
                                        confirmed = false,
                                    )
                            } catch (ex: Exception) {
                                pendingRestore = false
                                note = ex.message ?: "restore failed"
                            }
                        }
                    }) { Text("$whenText · ${e.reason.label}", color = Cyan) }
                }
            }
            ZipBackupControls(
                activity = activity,
                settings = settings,
                onNote = { note = it },
                onApplied = { external = false },
            )
            Text(
                "Export and import (JSON) cover launcher preferences only (dock, workspace, hidden/locked apps, grid, Island-tab lock); the zip also carries launcher settings and widget looks. The GitHub token, any VirusTotal API key, and other secrets are never included. Import always dry-runs and shows a preview diff; confirming still forces external control off. VictorLaunch never stores the fleet wrapping key — ask DroidCommand AI to export or import the encrypted fleet bundle.",
                color = Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Section("VictorSpaces recovery") {
            SpaceRecoverySettings(activity = activity, settings = settings, onNote = { note = it })
        }
        Section("Network Monitor") {
            Text(
                "Off until you turn it on. Watches signal and cell changes and warns about drops to 2G or sudden cell switches. Can lock the network type with Shizuku where the phone allows it.",
                color = Muted,
                fontSize = 13.sp,
            )
            Button(onClick = onNetwork, modifier = Modifier.padding(top = 8.dp)) { Text("Open Network Monitor") }
        }
        Section("Mods") {
            Text(
                "LSPosed, LSPatch, Geto and MMRL in one place, with a root and a no-root path for each. Off until you turn it on.",
                color = Muted,
                fontSize = 13.sp,
            )
            Button(onClick = onMods, modifier = Modifier.padding(top = 8.dp)) { Text("Open Mods") }
        }
        Section("Settings per app") {
            com.victorious.launch.perapp.PerAppSettingsSummary()
        }
        Section("Share targets") {
            Text(
                "Fleet apps (VictorSMS, Victorious Browser, File Manager, DroidCommand AI) show up in Android's share sheet once they are installed and their signing key is trusted.",
                color = Muted,
                fontSize = 13.sp,
            )
            Button(
                onClick = {
                    val installed = FleetSharePublisher.installedCerts(activity)
                    var n = 0
                    FleetShareCatalog.ALL.forEach { spec ->
                        spec.packageNames.forEach { pkg ->
                            installed[pkg]?.firstOrNull()?.let {
                                settings.putSharePin(pkg, it)
                                n++
                            }
                        }
                    }
                    FleetSharePublisher.publish(activity, settings)
                    note = "Trusted $n installed share-target cert(s)"
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Trust installed fleet share apps") }
        }
        Section("URL Tools") {
            Text(
                "Check, expand, shorten, or clean a link. Offline safety checks always run on this device. Online actions (VirusTotal, is.gd, expand) only run when you tap them. The VirusTotal key, if you save one, is stored like the GitHub token and is never exported.",
                color = Muted,
                fontSize = 13.sp,
            )
            Button(onClick = { activity.startActivity(UrlToolsActivity.intent(activity)) }, modifier = Modifier.padding(top = 8.dp)) { Text("URL Tools…") }
        }
        Section("Add-ons") {
            AddOnsList(
                activity = activity,
                settings = settings,
                onClose = { close() },
                onOpen = { id ->
                    when (id) {
                        com.victorious.launch.core.addons.AddOnId.NETWORK_MONITOR -> onNetwork()
                        com.victorious.launch.core.addons.AddOnId.DEVICE_STATS -> onDevice()
                        com.victorious.launch.core.addons.AddOnId.SEARCH_EXTRAS -> openPage(SettingsPage.SEARCH)
                        com.victorious.launch.core.addons.AddOnId.RECENTS -> onGestures()
                        com.victorious.launch.core.addons.AddOnId.ROOT_MODULES -> onMods()
                        else -> {}
                    }
                },
                onFleet = onFleet,
            )
        }
        Section("GitHub widgets") {
            Text(
                "Sign in with GitHub, pick your repositories and add pull request, Actions and release widgets to the home screen. The token stays encrypted on this phone and is never in a backup.",
                color = Muted,
                fontSize = 13.sp,
            )
            Button(onClick = onGitHub, modifier = Modifier.padding(top = 8.dp)) { Text("Open GitHub") }
        }
        Section("Device widgets") {
            Text(
                "Home-screen widgets for device info, root/Magisk/KernelSU status, CPU, RAM, battery and thermal status. Root detection checks files and packages only; su runs only if Dev panel → Allow root is on and you tap Refresh.",
                color = Muted,
                fontSize = 13.sp,
            )
            Button(onClick = onDevice, modifier = Modifier.padding(top = 8.dp)) { Text("Device widgets…") }
        }
        Section("Fleet apps") {
            Text(
                "Install or update your fleet apps from the live fleet feed. Each download is checked against its checksum and pinned signer, and Android asks you to confirm. A local fleet-manifest.json still works offline.",
                color = Muted,
                fontSize = 13.sp,
            )
            Button(onClick = onFleet, modifier = Modifier.padding(top = 8.dp)) { Text("Install / Update fleet apps") }
        }
        Section("Update VictorLaunch") {
            com.victorious.launch.update.SelfUpdateSection(activity)
        }
        Section("Help") {
            Button(onClick = onHelp) { Text("Open the manual") }
        }
        val currentNote = note
        if (currentNote != null && (page != null || query.isNotBlank())) {
            GlassCard(modifier = Modifier.padding(top = 12.dp), accent = LocalFleetColors.current.secondary) {
                Text(currentNote, color = LocalFleetColors.current.secondary)
            }
        }
        if (askContacts) {
            AlertDialog(
                onDismissRequest = { askContacts = false },
                title = { Text("Contacts in search") },
                text = {
                    Text(
                        "Android will ask whether VictorLaunch may read your contacts. They are used only to match what you type in drawer search, stay on the phone and are never saved by VictorLaunch.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        askContacts = false
                        contactsPermission.launch(android.Manifest.permission.READ_CONTACTS)
                    }) { Text("Continue") }
                },
                dismissButton = { TextButton(onClick = { askContacts = false }) { Text("Not now") } },
            )
        }
        if (askCalendar) {
            AlertDialog(
                onDismissRequest = { askCalendar = false },
                title = { Text("Calendar in At a Glance") },
                text = {
                    Text(
                        "Android will ask whether VictorLaunch may read your calendar. It reads only the next event within the next day and a half, to show its title and time on the home screen, and saves nothing.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        askCalendar = false
                        calendarPermission.launch(android.Manifest.permission.READ_CALENDAR)
                    }) { Text("Continue") }
                },
                dismissButton = { TextButton(onClick = { askCalendar = false }) { Text("Not now") } },
            )
        }
        if (confirmShizuku) {
            AlertDialog(
                onDismissRequest = { confirmShizuku = false },
                title = { Text("Enable Shizuku?") },
                text = {
                    Text(
                        "This lets VictorLaunch run freeze, hide, force-stop, usage-access grants and some Island commands as ADB (or root if you started Shizuku that way). It is off until you agree. The embedded Shizuku server is not in this build — the stock Shizuku app must be running.",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmShizuku = false
                            shizukuOn = true
                            settings.setShizukuEnabled(true)
                            VictorLaunchApp.instance.privileged.refreshBinding()
                            VictorLaunchApp.instance.shizuku.requestPermission()
                        },
                    ) { Text("Enable") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmShizuku = false }) { Text("Cancel") }
                },
            )
        }
        val report = pendingImport
        if (report != null) {
            AlertDialog(
                onDismissRequest = { pendingImport = null },
                title = { Text(if (pendingRestore) "Restore this automatic backup?" else "Apply launcher backup?") },
                text = {
                    Text(run {
                        val live = settings.backupPreferences()
                        val preview = report.preferences
                        if (preview != null) ConfigBackupDiff.render(ConfigBackupDiff.of(live, preview), report.notes)
                        else report.notes.joinToString("\n")
                    }.ifBlank { "Dry-run succeeded. External control will stay off." })
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val prefs = report.preferences?.copy(externalControlEnabled = false)
                            if (prefs != null) {
                                // Keep what's on the phone now, so this can be undone from the list.
                                com.victorious.launch.backup.AutoBackupStore.save(
                                    activity,
                                    settings,
                                    if (pendingRestore) com.victorious.launch.core.backup.AutoBackups.Reason.BEFORE_RESTORE
                                    else com.victorious.launch.core.backup.AutoBackups.Reason.BEFORE_IMPORT,
                                )
                                settings.applyPreferences(prefs)
                            }
                            pendingRestore = false
                            settings.setExternalControlEnabled(false)
                            external = false
                            pendingImport = null
                            note = "Import applied; external control remains off"
                        },
                    ) { Text("Apply") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingImport = null }) { Text("Cancel") }
                },
            )
        }
    }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val view = LocalSettingsView.current
    val section = SettingsCatalog.section(title)
    // One node per section, emitted only when it shows, so the page's layout tree keeps one shape.
    if (SettingsCatalog.shows(section, view.page, view.query)) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
            // Same look as the main Settings list: a small caps label over a rounded card.
            com.victorious.launch.ui.GroupLabel(
                if (view.query.isNotBlank()) "${section.page.title} · ${section.title}" else section.title,
            )
            GlassCard(padding = 16.dp) { content() }
        }
    }
}

@Composable
private fun ThemeScheduleRows(settings: AppSettings, onNote: (String) -> Unit) {
    var sched by remember { mutableStateOf(settings.themeSchedule()) }
    fun save(next: com.victorious.launch.core.theme.ThemeSchedule) {
        sched = next.clamped()
        settings.setThemeSchedule(sched)
    }
    Text("Dark theme on a schedule: ${sched.kind.label}", color = Cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    com.victorious.launch.core.theme.ThemeSchedule.Kind.entries.forEach { k ->
        ThemeChoice(k.label, sched.kind == k) {
            save(sched.copy(kind = k))
            onNote("Dark theme schedule: ${k.label.lowercase()}")
        }
    }
    if (sched.kind == com.victorious.launch.core.theme.ThemeSchedule.Kind.TIMES) {
        fun hh(min: Int) = com.victorious.launch.core.theme.ThemeSchedule.hhmm(min)
        Row {
            Text("Starts ${hh(sched.startMin)}", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
            TextButton(onClick = { save(sched.copy(startMin = sched.startMin - 30)) }) { Text("−30 min", color = Cyan) }
            TextButton(onClick = { save(sched.copy(startMin = sched.startMin + 30)) }) { Text("+30 min", color = Cyan) }
        }
        Row {
            Text("Ends ${hh(sched.endMin)}", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
            TextButton(onClick = { save(sched.copy(endMin = sched.endMin - 30)) }) { Text("−30 min", color = Cyan) }
            TextButton(onClick = { save(sched.copy(endMin = sched.endMin + 30)) }) { Text("+30 min", color = Cyan) }
        }
    }
    if (sched.kind != com.victorious.launch.core.theme.ThemeSchedule.Kind.OFF) {
        Text("Night theme", color = Muted, fontSize = 13.sp)
        com.victorious.launch.core.theme.ThemeSchedule.NIGHT_MODES.forEach { m ->
            ThemeChoice(m.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }, sched.nightMode == m) {
                save(sched.copy(nightMode = m))
            }
        }
        Text(
            "Outside the night window, the theme picked above stays. Times only; your location is never used.",
            color = Muted,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun BatteryAlertRows(settings: AppSettings, activity: Activity, onNote: (String) -> Unit) {
    val colors = LocalFleetColors.current
    var on by remember { mutableStateOf(settings.isBatteryAlertEnabled()) }
    var pct by remember { mutableStateOf(settings.batteryAlertPct()) }
    var canPost by remember { mutableStateOf(BatteryAlerts.canPost(activity)) }
    var askPermission by remember { mutableStateOf(false) }
    var showNotificationSettings by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        // Coming back from Android's notification settings should update the warning line.
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) canPost = BatteryAlerts.canPost(activity)
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun turnOn() {
        settings.setBatteryAlertEnabled(true)
        on = true
        BatteryAlerts.sync(activity)
        canPost = BatteryAlerts.canPost(activity)
        onNote("Low battery alert on at $pct%")
    }
    fun savePct(value: Int) {
        val next = BatteryAlert.clamp(value)
        pct = next
        settings.setBatteryAlertPct(next)
        if (on) BatteryAlerts.check(activity, BatteryAlerts.read(activity))
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) {
                showNotificationSettings = false
                turnOn()
            } else {
                showNotificationSettings = true
                onNote("Notifications were not allowed, so the low battery alert stays off.")
            }
        }
    Text(
        "Off until you turn it on. One notification when the battery drops to the level you pick, then quiet until you charge. Tap the alert to open Android's battery screen. No foreground service: VictorLaunch listens while it runs and checks about every 15 minutes otherwise, so the alert can come a few minutes late if Android closed VictorLaunch.",
        color = Muted,
        fontSize = 13.sp,
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Text("Remind me when battery is low", color = Label, modifier = Modifier.weight(1f))
        Switch(
            checked = on,
            onCheckedChange = { want ->
                if (!want) {
                    settings.setBatteryAlertEnabled(false)
                    on = false
                    BatteryAlerts.sync(activity)
                    onNote("Low battery alert off")
                } else if (BatteryAlerts.needsPermissionPrompt() &&
                    ContextCompat.checkSelfPermission(activity, android.Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    askPermission = true
                } else {
                    turnOn()
                }
            },
        )
    }
    Text("Alert at $pct%", color = Cyan, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { savePct(pct - 1) }, enabled = pct > BatteryAlert.MIN_PCT) { Text("−1%", color = Cyan) }
        Slider(
            value = pct.toFloat(),
            onValueChange = { pct = BatteryAlert.clamp(it.roundToInt()) },
            onValueChangeFinished = { savePct(pct) },
            valueRange = BatteryAlert.MIN_PCT.toFloat()..BatteryAlert.MAX_PCT.toFloat(),
            steps = BatteryAlert.MAX_PCT - BatteryAlert.MIN_PCT - 1,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { savePct(pct + 1) }, enabled = pct < BatteryAlert.MAX_PCT) { Text("+1%", color = Cyan) }
    }
    Text(
        "Pick any level from ${BatteryAlert.MIN_PCT}% to ${BatteryAlert.MAX_PCT}%. A new level counts from the next drop.",
        color = Muted,
        fontSize = 12.sp,
    )
    if ((on && !canPost) || showNotificationSettings) {
        Text(
            "Notifications for VictorLaunch are off, so the alert can't show.",
            color = colors.stale,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
        TextButton(
            onClick = {
                try {
                    activity.startActivity(BatteryAlerts.notificationSettingsIntent(activity))
                } catch (_: Exception) {
                    openNotificationListenerSettings(activity)
                }
            },
        ) { Text("Open notification settings", color = Cyan) }
    }
    if (askPermission) {
        AlertDialog(
            onDismissRequest = { askPermission = false },
            title = { Text("Low battery alert") },
            text = {
                Text(
                    "Android will ask whether VictorLaunch may send notifications. It sends the low battery alert only, once each time the battery drains to your level.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askPermission = false
                    permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { askPermission = false }) { Text("Not now") } },
        )
    }
}

/** One choice in a group: a radio button and its name on a full-width tappable row. */
@Composable
private fun ThemeChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .selectable(selected = selected, onClick = onClick, role = androidx.compose.ui.semantics.Role.RadioButton)
                .padding(vertical = 4.dp),
    ) {
        androidx.compose.material3.RadioButton(
            selected = selected,
            onClick = null,
            colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = Cyan, unselectedColor = Muted),
        )
        Text(label, color = Label, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp))
    }
}


private fun openNotificationListenerSettings(activity: android.app.Activity) {
    try {
        activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    } catch (_: Exception) {
        try {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (_: Exception) {
        }
    }
}
