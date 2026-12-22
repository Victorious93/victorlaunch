package com.victorious.launch.fleet

import android.app.Activity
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
    var canInstall by remember { mutableStateOf(canRequestInstalls(activity)) }
    fun refreshFeed() {
        scope.launch {
            busy = "feed"
            note = "Checking the fleet feed…"
            try {
                val text = withContext(Dispatchers.IO) { FleetDownloader.fetchFeed() }
                val manifest = FleetManifestCodec.parse(text)
                settings.setLastFleetManifestJson(text)
                rows = planFrom(activity, manifest, settings)
                val ready = rows.count { FleetDirectInstall.blocker(it, abis) == null }
                note = "Fleet feed from ${manifest.generatedAt.take(10)}: ${rows.size} apps, $ready to install or update."
            } catch (e: Exception) {
                note = "Couldn't read the fleet feed (${e.message ?: "no connection"}). Showing the last one saved."
            } finally {
                busy = null
            }
        }
    }
    fun installFromFeed(row: FleetPlanRow) {
        val asset = FleetDirectInstall.pickAsset(row.app, abis) ?: return
        scope.launch {
            busy = row.app.applicationId
            progress = ""
            try {
                val sizeMb = asset.sizeBytes / (1024 * 1024)
                val (file, digest) =
                    withContext(Dispatchers.IO) {
                        FleetDownloader.download(activity, asset) { done -> progress = "${done / (1024 * 1024)} / $sizeMb MB" }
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

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        TextButton(onClick = onClose) { Text("Close", color = Cyan) }
        Text("Install / Update fleet apps", color = Magenta, fontSize = 20.sp)
        Text(
            "Your apps come from the live fleet feed. Install or Update downloads the app from its " +
                "own GitHub release, checks its checksum and its signer against the key built into " +
                "VictorLaunch, then Android asks you to confirm. Apps whose signer isn't pinned stay " +
                "untrusted and won't install.",
            color = Muted,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
        )
        if (!canInstall) {
            Text(
                "Android needs your OK once before VictorLaunch can install apps.",
                color = Magenta,
                fontSize = 13.sp,
            )
            Button(onClick = {
                openInstallSetting(activity)
                canInstall = true // re-checked on the next tap; Android still refuses if it was not allowed
            }) { Text("Allow installs from VictorLaunch") }
        }
        Row {
            Button(enabled = busy == null, onClick = { refreshFeed() }) { Text("Check for updates") }
            TextButton(onClick = { pickManifest.launch(arrayOf("application/json", "*/*")) }) {
                Text("Load local manifest", color = Cyan)
            }
        }
        note?.let { Text(it, color = Cyan, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp)) }
        rows.forEach { row ->
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(row.app.name, color = Cyan, fontSize = 16.sp)
                Text(row.app.applicationId, color = Muted, fontSize = 12.sp)
                Text(
                    "manifest ${row.app.versionName} (${row.app.versionCode})  ·  installed " +
                        (row.installedVersionName ?: "—"),
                    color = Muted,
                    fontSize = 12.sp,
                )
                Text(stateLabel(row.state), color = if (row.trusted) Cyan else Magenta, fontSize = 12.sp)
                val blocker = FleetDirectInstall.blocker(row, abis)
                val asset = FleetDirectInstall.pickAsset(row.app, abis)
                if (blocker == null && asset != null) {
                    Row {
                        Button(
                            enabled = busy == null,
                            onClick = {
                                canInstall = canRequestInstalls(activity)
                                if (!canInstall) {
                                    note = "Allow installs from VictorLaunch first, then tap again."
                                } else {
                                    installFromFeed(row)
                                }
                            },
                        ) {
                            val verb = if (row.state == FleetRowState.NOT_INSTALLED) "Install" else "Update"
                            Text("$verb (${asset.sizeBytes / (1024 * 1024)} MB)")
                        }
                        TextButton(
                            enabled = busy == null,
                            onClick = {
                                pending = row
                                pickApk.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                            },
                        ) { Text("From a file…", color = Muted) }
                    }
                    if (busy == row.app.applicationId) {
                        Text("Downloading $progress", color = Cyan, fontSize = 12.sp)
                    }
                } else if (row.trusted && row.state != FleetRowState.UP_TO_DATE) {
                    Text(blocker ?: "", color = Muted, fontSize = 12.sp)
                    OutlinedButton(
                        onClick = {
                            pending = row
                            pickApk.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                        },
                    ) {
                        Text(if (row.state == FleetRowState.NOT_INSTALLED) "Install APK…" else "Update APK…")
                    }
                }
            }
        }
    }
}

private fun stateLabel(state: FleetRowState): String =
    when (state) {
        FleetRowState.NOT_INSTALLED -> "Not installed"
        FleetRowState.UP_TO_DATE -> "Installed — current"
        FleetRowState.UPDATE_AVAILABLE -> "Update available"
        FleetRowState.DOWNGRADE -> "Installed is newer than the manifest"
        FleetRowState.UNTRUSTED -> "Untrusted — no pin match (will not install)"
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
