package com.victorious.launch.fleet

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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.rememberCoroutineScope
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.victorious.launch.core.fleet.FleetDirectInstall
import com.victorious.launch.core.fleet.FleetListHides
import androidx.compose.foundation.horizontalScroll
import com.victorious.launch.core.fleet.FleetRepoLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One-tap fleet install/update. Opening the screen reads the live fleet feed
 * (Victorious93/fleet-manifest on GitHub Pages). Install or Update downloads that
 * app's release APK from its own GitHub repo, checks the SHA-256 against the feed
 * and the signer against the pin built into VictorLaunch, then hands it to the
 * system PackageInstaller, which always asks you to confirm. A local manifest and
 * a local APK still work for offline installs.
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
    var progress by remember { mutableStateOf("") }
    var progressFrac by remember { mutableStateOf(0f) }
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
        val asset = FleetDirectInstall.pickAsset(row.app, abis) ?: return
        scope.launch {
            busy = row.app.applicationId
            progress = ""
            progressFrac = 0f
            try {
                val sizeMb = asset.sizeBytes / (1024 * 1024)
                val (file, digest) =
                    withContext(Dispatchers.IO) {
                        FleetDownloader.download(activity, asset) { done ->
                            progress = "${done / (1024 * 1024)} of $sizeMb MB"
                            progressFrac = if (asset.sizeBytes > 0) (done.toFloat() / asset.sizeBytes).coerceIn(0f, 1f) else 0f
                        }
                    }
                val archive = withContext(Dispatchers.IO) { readArchive(activity, file.absolutePath) }
                if (!FleetDirectInstall.downloadMatches(row, asset, archive.certs, digest)) {
                    file.delete()
                    note = "Refused ${row.app.name}: the download's checksum or signer doesn't match. The feed may be out of date. Nothing was installed."
                    return@launch
                }
                if (!FleetPlanner.packageMatchesRow(row, archive.packageName)) {
                    file.delete()
                    note = "Refused ${row.app.name}: the download is ${archive.packageName ?: "not a readable app"}, not ${row.app.applicationId}. Nothing was installed."
                    return@launch
                }
                note = "${row.app.name}: " + withContext(Dispatchers.IO) { FleetApkInstaller.startSession(activity, file, row.app.applicationId) }
            } catch (e: Exception) {
                note = "${row.app.name}: ${e.message ?: "download failed"}"
            } finally {
                busy = null
                progress = ""
            }
        }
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
        if (!canInstall) note = "Allow installs from VictorLaunch first, then tap again." else installFromFeed(row)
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
                    downloading = busy == row.app.applicationId,
                    progress = progress,
                    progressFrac = progressFrac,
                    onInstall = { install(row) },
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
            .statusBarsPadding()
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
                "Each app comes from its own GitHub release, is checked against its checksum and the signer built into VictorLaunch, then Android asks you to confirm.",
                color = colors.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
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
    }
}

@Composable
private fun FleetRow(
    row: FleetPlanRow,
    blocker: String?,
    sizeBytes: Long?,
    busy: String?,
    downloading: Boolean,
    progress: String,
    progressFrac: Float,
    onInstall: () -> Unit,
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
            }
            val canFeedInstall = blocker == null && sizeBytes != null &&
                (row.state == FleetRowState.UPDATE_AVAILABLE || row.state == FleetRowState.NOT_INSTALLED)
            when {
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
                        enabled = !downloading,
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
        if (downloading) {
            LinearProgressIndicator(
                progress = { progressFrac },
                modifier = Modifier.fillMaxWidth().padding(start = 56.dp, top = 8.dp),
                color = colors.primary,
            )
            Text("Downloading $progress", color = colors.primary, fontSize = 12.sp, modifier = Modifier.padding(start = 56.dp, top = 4.dp))
        }
    }
}

private fun planFrom(activity: Activity, manifest: FleetManifest, settings: com.victorious.launch.prefs.AppSettings) =
    FleetPlanner.plan(manifest, FleetApps.installedMap(activity.packageManager), FleetApps.extraPins(settings))

/** Package name and signer certificates of an APK file that is not installed. */
private data class ApkArchive(val packageName: String?, val certs: List<String>)

private fun readArchive(activity: Activity, path: String): ApkArchive {
    val pm = activity.packageManager
    val flags =
        if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
    val info = pm.getPackageArchiveInfo(path, flags) ?: return ApkArchive(null, emptyList())
    val certs =
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                info.signingInfo?.apkContentsSigners.orEmpty().map { SigningCerts.sha256Colon(it.toByteArray()) }
            } else {
                @Suppress("DEPRECATION")
                info.signatures.orEmpty().map { SigningCerts.sha256Colon(it.toByteArray()) }
            }
        } catch (_: Exception) {
            emptyList()
        }
    return ApkArchive(info.packageName, certs)
}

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
