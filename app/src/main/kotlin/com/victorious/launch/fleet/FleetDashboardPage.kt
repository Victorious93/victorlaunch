package com.victorious.launch.fleet

import android.app.Activity
import androidx.compose.foundation.clickable
import com.victorious.launch.launcher.AppActions
import com.victorious.launch.core.fleet.FleetVpnToggles
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.victorious.launch.ui.StatusPill
import com.victorious.launch.ui.PillTone
import com.victorious.launch.ui.PackageIcon
import com.victorious.launch.ui.GlassCard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Button
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.fleet.DashboardInstall
import com.victorious.launch.core.fleet.FleetDashboardFactory
import com.victorious.launch.core.fleet.FleetListHides
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.victorious.launch.core.status.Freshness
import com.victorious.launch.core.status.PublishedTray
import com.victorious.launch.core.status.StatusTrayState
import com.victorious.launch.launcher.AppCatalog
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors

/** Bumped when the user removes apps from, or refreshes, the fleet app list, so both screens read it again. */
object FleetListEdits {
    var rev by mutableIntStateOf(0)
}

@Composable
fun FleetDashboardPage(
    settings: AppSettings,
    catalog: AppCatalog,
    activity: Activity,
    tray: PublishedTray?,
    trayNote: String,
    onLaunchPackage: (String) -> Unit,
    onOpenInstall: () -> Unit,
) {
    val colors = LocalFleetColors.current
    // Read the fleet feed here too, so the page knows what can be installed without a visit to
    // Install / Update first. Only when no feed is saved yet; Install / Update refreshes it.
    var feedRev by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        if (settings.lastFleetManifestJson() == null) {
            val text = withContext(Dispatchers.IO) { runCatching { FleetDownloader.fetchFeed() }.getOrNull() }
            if (text != null && runCatching { com.victorious.launch.core.fleet.FleetManifestCodec.parse(text) }.isSuccess) {
                settings.setLastFleetManifestJson(text)
                feedRev++
            }
        }
    }
    val dash =
        remember(tray, trayNote, settings.lastFleetManifestJson(), feedRev) {
            FleetDashboardFactory.build(
                manifest = FleetApps.loadManifest(settings),
                installed = FleetApps.installedMap(activity.packageManager),
                running = FleetApps.runningPackages(activity),
                tray = tray,
                extraPins = FleetApps.extraPins(settings),
                nowMs = System.currentTimeMillis(),
                trayNote = trayNote,
                labels = FleetApps.labels(activity.packageManager),
            )
        }
    val freshnessTone =
        when (dash.trayFreshness) {
            Freshness.FRESH -> PillTone.GOOD
            Freshness.STALE -> PillTone.WARN
            Freshness.EXPIRED -> PillTone.NEUTRAL
        }
    val installed = dash.rows.filter { it.install != DashboardInstall.NOT_INSTALLED }
    var hiddenFromList by remember(FleetListEdits.rev) { mutableStateOf(settings.fleetListHidden()) }
    var editList by remember { mutableStateOf(false) }
    val allMissing = dash.rows.filter { it.install == DashboardInstall.NOT_INSTALLED && !it.comingSoon }
    val missing = allMissing.filterNot { FleetListHides.isHidden(hiddenFromList, it.packages) }
    val allComingSoon = dash.rows.filter { it.comingSoon }
    val comingSoon = allComingSoon.filterNot { FleetListHides.isHidden(hiddenFromList, it.packages) }
    val removedCount = (allMissing.size - missing.size) + (allComingSoon.size - comingSoon.size)
    val updates = installed.count { it.install == DashboardInstall.UPDATE_AVAILABLE }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Fleet", color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${installed.size} installed" + if (updates > 0) " · $updates update" + (if (updates == 1) "" else "s") else "",
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                }
                StatusPill(
                    when (dash.trayFreshness) {
                        Freshness.FRESH -> "Live"
                        Freshness.STALE -> "Stale"
                        Freshness.EXPIRED -> "Offline"
                    },
                    freshnessTone,
                )
            }
            if (dash.tiles.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Settings → Add-ons → Router VPN off hides the router's VPN tile.
                    val routerVpnOn =
                        remember { com.victorious.launch.addons.AddOnRuntime.isOn(activity, com.victorious.launch.core.addons.AddOnId.ROUTER_VPN) }
                    dash.tiles.filter { routerVpnOn || it.domain.wire != "vpn" }.forEach { tile ->
                        val tone =
                            when {
                                tile.freshness == Freshness.EXPIRED || tile.state == StatusTrayState.UNKNOWN -> PillTone.NEUTRAL
                                tile.state == StatusTrayState.DOWN -> PillTone.BAD
                                tile.freshness == Freshness.STALE || tile.state == StatusTrayState.DEGRADED -> PillTone.WARN
                                else -> PillTone.GOOD
                            }
                        // The VPN tile is the router's: whichever router app owns router control (Mesh's
                        // router dashboard, else VictorMango). The Mesh tile keeps Mesh's own on/off.
                        val routerOwner =
                            if (tile.domain.wire == "vpn") {
                                remember(tile.id) { FleetCapabilityResolver.handoffPackage(activity, com.victorious.launch.core.fleet.FleetFeature.ROUTER_CONTROL) }
                            } else {
                                null
                            }
                        val togglePkg = routerOwner ?: FleetVpnToggles.packageForTrayDomain(tile.domain.wire)
                        val toggleActions =
                            when {
                                togglePkg == null -> emptyList()
                                tile.domain.wire == "vpn" -> FleetVpnToggles.routerActionsFor(togglePkg, FleetToggleResolver.capability(activity, togglePkg))
                                else -> FleetVpnToggles.actionsFor(togglePkg, FleetToggleResolver.capability(activity, togglePkg))
                            }
                        // The router tile opens the router-control owner, whichever fleet app that is.
                        val routerOpen =
                            if (tile.domain.wire != "vpn") {
                                null
                            } else {
                                remember(tile.id) {
                                    FleetCapabilityResolver.handoffPackage(activity, com.victorious.launch.core.fleet.FleetFeature.ROUTER_CONTROL)
                                        ?.let { pkg -> FleetCapabilityResolver.routerControlIntent(activity, pkg) }
                                }
                            }
                        var menu by remember(tile.id) { mutableStateOf(false) }
                        Box {
                            StatusPill(
                                FleetDashboardFactory.tileLabel(tile),
                                tone,
                                modifier = if (toggleActions.isEmpty() && routerOpen == null) Modifier else Modifier.clickable { menu = true },
                            )
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                if (routerOpen != null) {
                                    DropdownMenuItem(
                                        text = { Text("Open router controls", color = colors.onBackground, fontSize = 13.sp) },
                                        onClick = {
                                            menu = false
                                            runCatching { activity.startActivity(android.content.Intent(routerOpen).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                        },
                                    )
                                }
                                toggleActions.forEach { act ->
                                    DropdownMenuItem(
                                        text = { Text(act.label, color = colors.onBackground, fontSize = 13.sp) },
                                        onClick = {
                                            menu = false
                                            AppActions.startPublic(activity, act)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (!dash.hasManifest || !dash.usageAccess) {
            GlassCard(accent = colors.secondary) {
                Text("Finish setting up the fleet page", color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (!dash.hasManifest) {
                    Text("Check the fleet feed to see new versions.", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
                if (!dash.usageAccess) {
                    Text("Allow usage access to see which fleet apps are running.", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!dash.hasManifest) {
                        Button(onClick = onOpenInstall) { Text("Check for updates") }
                    }
                    if (!dash.usageAccess) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                } catch (_: android.content.ActivityNotFoundException) {
                                    // Some phones have no usage access screen; nothing to open.
                                }
                            },
                        ) { Text("Allow usage access") }
                    }
                }
            }
        }
        if (installed.isNotEmpty()) {
            GlassCard(padding = 8.dp) {
                installed.forEach { row ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = row.canLaunch) { onLaunchPackage(row.packageName) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PackageIcon(row.packageName, row.name, size = 40.dp)
                        Column(Modifier.weight(1f)) {
                            Text(row.name, color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            val detail =
                                listOfNotNull(
                                    row.installedVersionName?.let { "v$it" },
                                    if (dash.usageAccess) FleetDashboardFactory.runningLabel(row.running, true) else null,
                                    row.trayState?.takeIf {
                                        row.kind != com.victorious.launch.core.fleet.FleetKind.OTHER &&
                                            row.kind != com.victorious.launch.core.fleet.FleetKind.CONTROLLER
                                    }?.name?.lowercase(),
                                ).joinToString(" · ")
                            if (detail.isNotEmpty()) Text(detail, color = colors.muted, fontSize = 12.sp)
                            fleetUpdatedLabel(row.publishedAt)?.let { Text(it, color = colors.muted, fontSize = 11.sp) }
                        }
                        if (row.install == DashboardInstall.UPDATE_AVAILABLE) {
                            OutlinedButton(onClick = onOpenInstall) { Text("Update") }
                        } else {
                            StatusPill(FleetDashboardFactory.installLabel(row.install), installTone(row.install))
                        }
                        FleetRepoMenu(activity, row.name, row.repo)
                    }
                }
                TextButton(onClick = { editList = true }, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text("Edit list", color = colors.primary)
                }
            }
        }
        // Apps with a build in the feed: each gets its own Install button, like Install / Update.
        if (missing.isNotEmpty()) {
            val abis = remember { android.os.Build.SUPPORTED_ABIS.toList() }
            val plans =
                remember(settings.lastFleetManifestJson(), feedRev) {
                    FleetApps.loadManifest(settings)?.let { m ->
                        com.victorious.launch.core.fleet.FleetPlanner
                            .plan(m, FleetApps.installedMap(activity.packageManager), FleetApps.extraPins(settings))
                            .associateBy { it.app.applicationId }
                    }.orEmpty()
                }
            GlassCard(padding = 8.dp) {
                Text(
                    "Ready to install",
                    color = colors.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                missing.forEach { row ->
                    val plan = row.packages.firstNotNullOfOrNull { plans[it] }
                    val canInstall =
                        plan != null && plan.trusted &&
                            com.victorious.launch.core.fleet.FleetDirectInstall.pickAsset(plan.app, abis) != null
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (plan != null) FleetAppIcon(plan.app, installed = false, size = 40.dp) else PackageIcon(row.packageName, row.name, size = 40.dp)
                        Column(Modifier.weight(1f)) {
                            Text(row.name, color = colors.onBackground, fontSize = 15.sp)
                            row.manifestVersionName?.let { Text(it, color = colors.muted, fontSize = 12.sp) }
                            fleetUpdatedLabel(row.publishedAt)?.let { Text(it, color = colors.muted, fontSize = 11.sp) }
                        }
                        if (canInstall) {
                            Button(onClick = {
                                if (android.os.Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
                                    // Install / Update walks through allowing installs from VictorLaunch.
                                    onOpenInstall()
                                } else {
                                    FleetUpdates.enqueue(activity, plan!!)
                                    android.widget.Toast.makeText(activity, "${row.name}: downloading. A notification shows how it ends.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("Install") }
                        } else {
                            OutlinedButton(onClick = onOpenInstall) { Text("Details") }
                        }
                        FleetRepoMenu(activity, row.name, row.repo)
                    }
                }
            }
        }
        if (missing.isNotEmpty() || removedCount > 0) {
            GlassCard(onClick = onOpenInstall) {
                Text("Install / Update", color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    if (missing.isEmpty()) "You removed every app from this list." else "Every download, update and its checks, in one place.",
                    color = colors.muted,
                    fontSize = 13.sp,
                    maxLines = 3,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(
                    Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(onClick = onOpenInstall) { Text("Open Install / Update") }
                    if (missing.isNotEmpty() || comingSoon.isNotEmpty()) {
                        TextButton(onClick = { editList = true }) { Text("Edit list", color = colors.primary) }
                    }
                    if (removedCount > 0) {
                        TextButton(onClick = {
                            hiddenFromList = FleetListHides.restoreAll()
                            settings.setFleetListHidden(hiddenFromList)
                            FleetListEdits.rev++
                        }) { Text("Refresh list ($removedCount removed)", color = colors.primary) }
                    }
                }
            }
        }
        if (editList) {
            AlertDialog(
                onDismissRequest = { editList = false },
                title = { Text("Edit the fleet app list") },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        Text(
                            "Removed apps leave this list and Install / Update. Tap Refresh list to bring them back.",
                            color = colors.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        val editable = missing + comingSoon
                        if (editable.isEmpty()) Text("Nothing left to remove.", color = colors.muted, fontSize = 13.sp)
                        editable.forEach { row ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(row.name, color = colors.onBackground, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    hiddenFromList = FleetListHides.hide(hiddenFromList, row.packages)
                                    settings.setFleetListHidden(hiddenFromList)
                                    FleetListEdits.rev++
                                }) { Text("Remove", color = colors.secondary) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { editList = false }) { Text("Done", color = colors.primary) } },
                containerColor = colors.surface,
                titleContentColor = colors.onBackground,
                textContentColor = colors.onBackground,
            )
        }
        if (comingSoon.isNotEmpty()) {
            GlassCard(padding = 8.dp) {
                Text(
                    "Coming soon",
                    color = colors.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
                Text(
                    "These fleet apps have no download in the feed yet.",
                    color = colors.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                comingSoon.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ComingSoonIcon(row)
                        Text(row.name, color = colors.onBackground, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        StatusPill("Coming soon", PillTone.NEUTRAL)
                        FleetRepoMenu(activity, row.name, row.repo)
                    }
                }
            }
        }
        WorkingTogetherCard(activity, settings.lastFleetManifestJson())
    }
}

/** Not installed and not in the feed: the app's store icon from its own repo, else a letter tile. */
@Composable
private fun ComingSoonIcon(row: com.victorious.launch.core.fleet.FleetDashboardRow) {
    val repo = row.repo
    if (repo == null) {
        PackageIcon(row.packageName, row.name, size = 40.dp)
        return
    }
    val app =
        remember(row.packageName, repo) {
            com.victorious.launch.core.fleet.FleetApp(
                id = row.id,
                name = row.name,
                repo = repo,
                applicationId = row.packageName,
                versionName = "",
                versionCode = 0,
                debugBuild = false,
                releaseTag = "HEAD",
                certSha256 = null,
                assets = emptyList(),
            )
        }
    FleetAppIcon(app, installed = false, size = 40.dp)
}

/** Which fleet app owns each feature VictorLaunch also has, and whether it has taken over. */
@Composable
private fun WorkingTogetherCard(activity: Activity, key: Any?) {
    val colors = LocalFleetColors.current
    val rows = remember(key) { FleetCapabilityResolver.all(activity) }
    GlassCard {
        Text("Working together", color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(
            "When a fleet app does something VictorLaunch also does, the fleet app takes it over. Anything that sends your words needs a pinned signature.",
            color = colors.muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
        rows.forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(row.owner.feature.title, color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(row.line(), color = colors.muted, fontSize = 12.sp)
                }
                StatusPill(
                    when (row.state) {
                        com.victorious.launch.core.fleet.OwnerState.HANDED_OFF -> row.owner.appName
                        com.victorious.launch.core.fleet.OwnerState.UNVERIFIED -> "Not pinned"
                        com.victorious.launch.core.fleet.OwnerState.NOT_INSTALLED -> "Built-in"
                    },
                    when (row.state) {
                        com.victorious.launch.core.fleet.OwnerState.HANDED_OFF -> PillTone.GOOD
                        com.victorious.launch.core.fleet.OwnerState.UNVERIFIED -> PillTone.WARN
                        com.victorious.launch.core.fleet.OwnerState.NOT_INSTALLED -> PillTone.NEUTRAL
                    },
                )
            }
        }
    }
}

private fun installTone(install: DashboardInstall): PillTone =
    when (install) {
        DashboardInstall.UP_TO_DATE, DashboardInstall.INSTALLED -> PillTone.GOOD
        DashboardInstall.UPDATE_AVAILABLE, DashboardInstall.DOWNGRADE -> PillTone.WARN
        DashboardInstall.UNTRUSTED -> PillTone.BAD
        DashboardInstall.NOT_INSTALLED -> PillTone.NEUTRAL
    }
