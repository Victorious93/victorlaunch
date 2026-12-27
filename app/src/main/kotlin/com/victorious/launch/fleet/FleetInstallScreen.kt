package com.victorious.launch.fleet

import android.Manifest
import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.GlassCard
import com.victorious.launch.ui.GroupLabel
import com.victorious.launch.ui.PillTone
import com.victorious.launch.ui.ScreenHeader
import com.victorious.launch.ui.StatusPill
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.fleet.FleetManifest
import com.victorious.launch.core.fleet.FleetManifestCodec
import com.victorious.launch.core.fleet.FleetPlanRow
import com.victorious.launch.core.fleet.FleetPlanner
import com.victorious.launch.core.fleet.FleetRowState
import com.victorious.launch.security.SigningCerts
import com.victorious.launch.theme.Cyan
import com.victorious.launch.theme.Magenta
import com.victorious.launch.theme.Muted
import com.victorious.launch.VictorLaunchApp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Switch
import com.victorious.launch.core.fleet.FleetUpdateRules
import com.victorious.launch.core.fleet.FleetUpdateState
import androidx.compose.runtime.rememberCoroutineScope
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.victorious.launch.core.fleet.FleetDirectInstall
import com.victorious.launch.core.fleet.FleetListHides
import androidx.compose.foundation.horizontalScroll
import com.victorious.launch.core.fleet.FleetRepoLinks
import com.victorious.launch.ui.pageInsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One-tap fleet install/update. Opening the screen reads the live fleet feed
 * (Victorious93/fleet-manifest on GitHub Pages). Install or Update downloads that
 * app's release APK from its own GitHub repo, checks the SHA-256 against the feed
 * and the signer against the pin built into VictorLaunch, then installs it. That
 * runs as a background job ([FleetUpdates]), so it keeps going when you leave this
 * screen; see [FleetUpdateRules] for when Android asks you to confirm. A local
 * manifest and a local APK still work for offline installs.
 */
@Composable
fun FleetInstallScreen(activity: Activity, onClose: () -> Unit) {
    val settings = VictorLaunchApp.instance.settings
    var note by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf<List<FleetPlanRow>>(emptyList()) }
    var pending by remember { mutableStateOf<FleetPlanRow?>(null) }
    val scope = rememberCoroutineScope()
    val abis = remember { Build.SUPPORTED_ABIS.toList() }
    var busy by remember { mutableStateOf<String?>(null) }
    val jobs by FleetUpdates.states.collectAsState()
    var silent by remember { mutableStateOf(FleetUpdates.silentAllowed(activity)) }
    val askNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { /* the job runs either way */ }
    var feedDate by remember { mutableStateOf<String?>(null) }
    var canInstall by remember { mutableStateOf(canRequestInstalls(activity)) }
    var hiddenFromList by remember { mutableStateOf(settings.fleetListHidden()) }
    fun removeFromList(row: FleetPlanRow) {
        hiddenFromList = FleetListHides.hide(hiddenFromList, listOf(row.app.applicationId))
        settings.setFleetListHidden(hiddenFromList)
        FleetListEdits.rev++
        note = "Removed ${row.app.name} from the list. Tap Refresh list to bring it back."
    }
    fun refreshFeed() {
        scope.launch {
            busy = "feed"
            note = "Checking the fleet feed…"
            try {
                val text = withContext(Dispatchers.IO) { FleetDownloader.fetchFeed() }
                val manifest = FleetManifestCodec.parse(text)
                settings.setLastFleetManifestJson(text)
                rows = planFrom(activity, manifest, settings)
                feedDate = manifest.generatedAt.take(10)
                note = null
            } catch (e: Exception) {
                note = "Couldn't read the fleet feed (${e.message ?: "no connection"}). Showing the last one saved."
            } finally {
                busy = null
            }
        }
    }
    fun refreshList() {
        hiddenFromList = FleetListHides.restoreAll()
        settings.setFleetListHidden(hiddenFromList)
        FleetListEdits.rev++
        note = null
        refreshFeed()
    }
    fun installFromFeed(row: FleetPlanRow) {
        if (FleetDirectInstall.pickAsset(row.app, abis) == null) return
        if (Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        FleetUpdates.enqueue(activity, row)
        note = "${row.app.name}: downloading in the background. You can leave this screen; a notification shows how it ends."
    }
    // A finished job changes what's installed, so plan the rows again.
    val doneCount = jobs.values.count { it is FleetUpdateState.Done }
    LaunchedEffect(doneCount) {
        if (doneCount > 0) FleetApps.loadManifest(settings)?.let { rows = planFrom(activity, it, settings) }
    }
    LaunchedEffect(Unit) {
        val saved = FleetApps.loadManifest(settings)
        if (saved != null && rows.isEmpty()) {
            rows = planFrom(activity, saved, settings)
        }
        refreshFeed()
    }
    val pickManifest =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            try {
                val text = activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("empty")
                val manifest = FleetManifestCodec.parse(text)
                settings.setLastFleetManifestJson(text)
                rows = planFrom(activity, manifest, settings)
                note = "Loaded ${rows.size} fleet app(s) from local manifest (schema v1)."
            } catch (e: Exception) {
                note = e.message ?: "manifest failed"
            }
        }
    val pickApk =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val row = pending
            pending = null
            if (uri == null || row == null) return@rememberLauncherForActivityResult
            try {
                val file = FleetApkInstaller.copyToCache(activity, uri)
                val digest = FleetApkInstaller.sha256Hex(file)
                val archive = readArchive(activity, file.absolutePath)
                if (!FleetPlanner.apkMatchesRow(row, archive.certs, digest)) {
                    note = "Refused ${row.app.name}: APK cert or SHA-256 does not match the pinned manifest row."
                    file.delete()
                    return@rememberLauncherForActivityResult
                }
                if (!FleetPlanner.packageMatchesRow(row, archive.packageName)) {
                    note = "Refused ${row.app.name}: that APK is ${archive.packageName ?: "not a readable app"}, not ${row.app.applicationId}."
                    file.delete()
                    return@rememberLauncherForActivityResult
                }
                note = FleetApkInstaller.startSession(activity, file, row.app.applicationId)
            } catch (e: Exception) {
                note = e.message ?: "install failed"
            }
        }

    val colors = LocalFleetColors.current
    val removedCount = rows.count { FleetListHides.isHidden(hiddenFromList, listOf(it.app.applicationId)) }
    val shown = rows.filterNot { FleetListHides.isHidden(hiddenFromList, listOf(it.app.applicationId)) }
    val updates = shown.filter { it.state == FleetRowState.UPDATE_AVAILABLE }
    val toGet = shown.filter { it.state == FleetRowState.NOT_INSTALLED }
    val current = shown.filter { it.state == FleetRowState.UP_TO_DATE || it.state == FleetRowState.DOWNGRADE }
    val untrusted = shown.filter { it.state == FleetRowState.UNTRUSTED }
    fun pickFile(row: FleetPlanRow) {
        pending = row
        pickApk.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
    }
    fun install(row: FleetPlanRow) {
        canInstall = canRequestInstalls(activity)
        val privileged = silent && (VictorLaunchApp.instance.privileged.isReady() || settings.isRootShellAllowed())
        if (!canInstall && !privileged) note = "Allow installs from VictorLaunch first, then tap again." else installFromFeed(row)
    }
    @Composable
    fun Group(title: String, list: List<FleetPlanRow>) {
        if (list.isEmpty()) return
        GroupLabel("$title · ${list.size}")
        GlassCard(padding = 8.dp) {
            list.forEachIndexed { i, row ->
                if (i > 0) HorizontalDivider(color = colors.muted.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 8.dp))
                FleetRow(
                    row = row,
                    blocker = FleetDirectInstall.blocker(row, abis),
                    sizeBytes = FleetDirectInstall.pickAsset(row.app, abis)?.sizeBytes,
                    busy = busy,
                    job = jobs[row.app.applicationId],
                    onInstall = { install(row) },
                    onConfirm = {
                        FleetUpdates.pendingConfirm(row.app.applicationId)?.let {
                            try {
                                activity.startActivity(Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (e: Exception) {
                                note = "${row.app.name}: couldn't open Android's confirm screen (${e.message})"
                            }
                        }
                    },
                    onCancel = { FleetUpdates.cancel(activity, row.app.applicationId) },
                    onFromFile = { pickFile(row) },
                    onRemove = { removeFromList(row) },
                    onOpenRepo = { openFleetRepo(activity, row.app.repo) },
                )
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .pageInsets()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        ScreenHeader(
            title = "Install / Update",
            subtitle = feedDate?.let { "Fleet feed from $it" } ?: "Fleet apps from the live feed",
            onBack = onClose,
        ) {
            if (busy == "feed") {
                CircularProgressIndicator(modifier = Modifier.size(22.dp).padding(end = 4.dp), strokeWidth = 2.dp, color = colors.primary)
            } else {
                IconButton(onClick = { refreshFeed() }, enabled = busy == null) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Check for updates", tint = colors.primary)
                }
            }
        }
        GlassCard {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill("${updates.size} update" + if (updates.size == 1) "" else "s", if (updates.isEmpty()) PillTone.NEUTRAL else PillTone.WARN)
                StatusPill("${current.size} installed", PillTone.GOOD)
                StatusPill("${toGet.size} to get", PillTone.INFO)
            }
            Text(
                "Each app comes from its own GitHub release and is checked against its checksum and the signer built into VictorLaunch. Updates keep going in the background after you leave this screen.",
                color = colors.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Install without asking", color = colors.onBackground, fontSize = 14.sp)
                    Text(
                        "Uses Shizuku or root when you've turned them on, so Android shows no prompt. Without them, Android 12+ still skips the prompt for updates of apps VictorLaunch installed; anything else gets a Tap to finish notification.",
                        color = colors.muted,
                        fontSize = 12.sp,
                    )
                }
                Switch(
                    checked = silent,
                    onCheckedChange = {
                        silent = it
                        FleetUpdates.setSilentAllowed(activity, it)
                    },
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { pickManifest.launch(arrayOf("application/json", "*/*")) }) {
                    Text("Load a local manifest", color = colors.primary)
                }
                if (removedCount > 0) {
                    TextButton(onClick = { refreshList() }, enabled = busy == null) {
                        Text("Refresh list ($removedCount removed)", color = colors.primary)
                    }
                }
            }
        }
        if (!canInstall) {
            GlassCard(modifier = Modifier.padding(top = 12.dp), accent = colors.stale) {
                Text("Android needs your OK once before VictorLaunch can install apps.", color = colors.onBackground, fontSize = 14.sp)
                Button(
                    onClick = {
                        openInstallSetting(activity)
                        canInstall = true // re-checked on the next tap; Android still refuses if it was not allowed
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text("Allow installs from VictorLaunch") }
            }
        }
        note?.let {
            GlassCard(modifier = Modifier.padding(top = 12.dp), accent = colors.secondary) {
                Text(it, color = colors.secondary, fontSize = 13.sp)
            }
        }
        if (rows.isNotEmpty() && shown.isEmpty()) {
            Text("You removed every app from this list. Tap Refresh list to bring them back.", color = colors.muted, modifier = Modifier.padding(top = 16.dp))
        }
        if (rows.isEmpty() && busy == null) {
            Text("No fleet apps yet. Tap the refresh button to read the fleet feed.", color = colors.muted, modifier = Modifier.padding(top = 16.dp))
        }
        Group("Updates", updates)
        Group("Get", toGet)
        Group("Installed", current)
        Group("Can't install", untrusted)
        // Fleet apps on the phone that the feed has no release for (Victorious Browser, VictorBots…):
        // shown so they aren't missing from the list, but VictorLaunch can't update them.
        val outside =
            remember(rows) {
                com.victorious.launch.core.fleet.FleetOutsideFeed.installed(
                    FleetApps.loadManifest(settings),
                    FleetApps.installedMap(activity.packageManager),
                )
            }
        if (outside.isNotEmpty()) {
            GroupLabel("On this phone, not in the feed · ${outside.size}")
            GlassCard(padding = 12.dp) {
                outside.forEach { (app, version) ->
                    Text(
                        if (version.isBlank()) app.name else "${app.name} · v$version",
                        color = colors.onBackground,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                Text(
                    "The fleet feed has no release for these yet, so VictorLaunch can't check or install updates for them.",
                    color = colors.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        // Fleet apps with no published build yet (VictorBots, Victorious Browser, Victorious Flash…):
        // listed so none goes missing; each installs here once its repo publishes a release.
        val coming =
            remember(rows) {
                com.victorious.launch.core.fleet.FleetOutsideFeed.noBuildYet(
                    FleetApps.loadManifest(settings),
                    FleetApps.installedMap(activity.packageManager),
                ).filterNot { FleetListHides.isHidden(hiddenFromList, it.packages) }
            }
        if (coming.isNotEmpty()) {
            GroupLabel("No build yet · ${coming.size}")
            GlassCard(padding = 8.dp) {
                coming.forEachIndexed { i, app ->
                    if (i > 0) HorizontalDivider(color = colors.muted.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(app.name, color = colors.onBackground, fontSize = 15.sp)
                            Text("Coming soon: no release with an APK yet", color = colors.muted, fontSize = 12.sp)
                        }
                        TextButton(onClick = { openFleetRepo(activity, app.repo) }) { Text("Repo", color = colors.primary) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FleetRow(
    row: FleetPlanRow,
    blocker: String?,
    sizeBytes: Long?,
    busy: String?,
    job: FleetUpdateState?,
    onInstall: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onFromFile: () -> Unit,
    onRemove: () -> Unit,
    onOpenRepo: () -> Unit,
) {
    val colors = LocalFleetColors.current
    var menu by remember { mutableStateOf(false) }
    val mb = sizeBytes?.let { " · ${it / (1024 * 1024)} MB" }.orEmpty()
    val detail =
        when (row.state) {
            FleetRowState.UPDATE_AVAILABLE -> "v${row.installedVersionName ?: "?"} → v${row.app.versionName}$mb"
            FleetRowState.NOT_INSTALLED -> "v${row.app.versionName}$mb"
            FleetRowState.UP_TO_DATE -> "v${row.installedVersionName ?: row.app.versionName} · up to date"
            FleetRowState.DOWNGRADE -> "v${row.installedVersionName} · newer than the feed (v${row.app.versionName})"
            FleetRowState.UNTRUSTED -> "Signer isn't pinned, so it won't install"
        }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FleetAppIcon(row.app, installed = row.installedVersionName != null, size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(row.app.name, color = colors.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(detail, color = colors.muted, fontSize = 12.sp)
                fleetUpdatedLabel(row.app.publishedAt)?.let { Text(it, color = colors.muted, fontSize = 11.sp) }
            }
            val canFeedInstall = blocker == null && sizeBytes != null &&
                (row.state == FleetRowState.UPDATE_AVAILABLE || row.state == FleetRowState.NOT_INSTALLED)
            when {
                job is FleetUpdateState.NeedsConfirm ->
                    Button(onClick = onConfirm, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        Text("Finish")
                    }
                job?.running == true ->
                    OutlinedButton(onClick = onCancel, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        Text("Cancel")
                    }
                canFeedInstall ->
                    Button(onClick = onInstall, enabled = busy == null, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        Text(if (row.state == FleetRowState.NOT_INSTALLED) "Install" else "Update")
                    }
                row.state == FleetRowState.UP_TO_DATE -> StatusPill("Current", PillTone.GOOD)
                row.state == FleetRowState.DOWNGRADE -> StatusPill("Newer", PillTone.INFO)
                row.state == FleetRowState.UNTRUSTED -> StatusPill("Untrusted", PillTone.BAD)
                else -> StatusPill("From a file", PillTone.NEUTRAL)
            }
            val repoUrl = FleetRepoLinks.url(row.app.repo)
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More for ${row.app.name}", tint = colors.muted)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (repoUrl != null) {
                        DropdownMenuItem(
                            text = { Text("Open on GitHub") },
                            onClick = {
                                menu = false
                                onOpenRepo()
                            },
                        )
                    }
                    if (row.trusted) {
                        DropdownMenuItem(
                            text = { Text("Install from a file…") },
                            enabled = busy == null,
                            onClick = {
                                menu = false
                                onFromFile()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Remove from this list") },
                        onClick = {
                            menu = false
                            onRemove()
                        },
                    )
                }
            }
        }
        if (blocker != null && row.trusted && row.state != FleetRowState.UP_TO_DATE && row.state != FleetRowState.DOWNGRADE) {
            Text(blocker, color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 56.dp, top = 4.dp))
        }
        if (job != null) when (job) {
            is FleetUpdateState.Downloading -> {
                LinearProgressIndicator(
                    progress = { job.fraction },
                    modifier = Modifier.fillMaxWidth().padding(start = 56.dp, top = 8.dp),
                    color = colors.primary,
                )
                Text(job.describe(row.app.name).removePrefix("${row.app.name}: "), color = colors.primary, fontSize = 12.sp, modifier = Modifier.padding(start = 56.dp, top = 4.dp))
            }
            is FleetUpdateState.Failed ->
                Text(job.describe(row.app.name), color = colors.secondary, fontSize = 12.sp, modifier = Modifier.padding(start = 56.dp, top = 4.dp))
            else -> {
                if (job.running) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(start = 56.dp, top = 8.dp), color = colors.primary)
                }
                Text(job.describe(row.app.name), color = colors.primary, fontSize = 12.sp, modifier = Modifier.padding(start = 56.dp, top = 4.dp))
            }
        }
    }
}

private fun planFrom(activity: Activity, manifest: FleetManifest, settings: com.victorious.launch.prefs.AppSettings) =
    FleetPlanner.plan(
        com.victorious.launch.core.fleet.FleetCatalog.publicOnly(manifest),
        FleetApps.installedMap(activity.packageManager),
        FleetApps.extraPins(settings),
    )

private fun canRequestInstalls(activity: Activity): Boolean =
    Build.VERSION.SDK_INT < 26 || activity.packageManager.canRequestPackageInstalls()

private fun openInstallSetting(activity: Activity) {
    if (Build.VERSION.SDK_INT < 26) return
    try {
        activity.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")),
        )
    } catch (_: Exception) {
        activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
    }
}

/** "Updated Dec 23" from the release's publish time, in the phone's time zone. */
internal fun fleetUpdatedLabel(publishedAt: String?): String? =
    com.victorious.launch.core.fleet.FleetDates.updatedLabel(publishedAt, java.time.ZoneId.systemDefault(), java.time.Instant.now())
