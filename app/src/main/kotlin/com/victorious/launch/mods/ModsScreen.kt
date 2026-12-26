package com.victorious.launch.mods

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.GlassCard
import com.victorious.launch.ui.IconBadge
import com.victorious.launch.ui.PackageIcon
import com.victorious.launch.ui.PillTone
import com.victorious.launch.ui.ScreenHeader
import com.victorious.launch.ui.StatusPill
import com.victorious.launch.ui.pageInsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import android.os.Build
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.launcher.AppCatalog
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.Cyan
import com.victorious.launch.theme.Magenta
import com.victorious.launch.theme.Muted
import java.io.File

@Composable
fun ModsScreen(
    settings: AppSettings,
    catalog: AppCatalog,
    activity: Activity,
    onClose: () -> Unit,
    onOpenMyModules: (() -> Unit)? = null,
) {
    var master by remember { mutableStateOf(settings.isModsMasterEnabled()) }
    var enabledMap by remember {
        mutableStateOf(ModsTool.entries.associateWith { settings.isModEnabled(it) })
    }
    var confirmMaster by remember { mutableStateOf(false) }
    var pendingTool by remember { mutableStateOf<ModsTool?>(null) }
    var pendingRootInstall by remember { mutableStateOf<RootModuleKind?>(null) }
    var pendingZipPath by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val installedRootManagers = remember { ModsIntents.installedPackages(activity.packageManager, RootManagers.PACKAGES.keys) }
    val installed =
        remember {
            ModsIntents.installedPackages(
                activity.packageManager,
                ModsTool.entries.flatMap { it.stockPackages },
            )
        }
    val patchedApkPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            note =
                try {
                    PatchedApkInstaller.startSession(activity, uri)
                } catch (e: Exception) {
                    e.message ?: "install session failed"
                }
        }
    val moduleZipPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val kind = pendingRootInstall
            if (uri == null || kind == null) {
                pendingRootInstall = null
                return@rememberLauncherForActivityResult
            }
            pendingRootInstall = null
            val copied = copyZipForRootInstall(activity, uri)
            if (copied == null) {
                note = "Could not copy the zip into app storage"
                return@rememberLauncherForActivityResult
            }
            val err = RootModuleInstallRequest(kind, copied).validate()
            if (err != null) {
                note = err
                return@rememberLauncherForActivityResult
            }
            pendingZipPath = copied
            pendingRootInstall = kind
        }

    val colors = LocalFleetColors.current
    val scope = rememberCoroutineScope()
    var scan by remember { mutableStateOf<XposedScan?>(null) }
    var scanFailed by remember { mutableStateOf(false) }
    var scanRun by remember { mutableStateOf(0) }
    LaunchedEffect(scanRun) {
        scanFailed = false
        val result = withContext(Dispatchers.IO) { runCatching { XposedScanner.scan(activity.packageManager, activity.packageName) } }
        scan = result.getOrNull()
        scanFailed = result.isFailure
    }
    var progress by remember { mutableStateOf<Map<ModsTool, String>>(emptyMap()) }
    var savedZip by remember { mutableStateOf<java.io.File?>(null) }
    fun startDownload(source: ModsSource) {
        val tool = source.tool
        scope.launch {
            progress = progress + (tool to "Checking ${source.label}…")
            val result =
                withContext(Dispatchers.IO) {
                    runCatching<Pair<java.io.File?, String>> {
                        val release = ModsDownloader.latest(source)
                        val asset = ModsDownloads.pickAsset(release, source) ?: return@runCatching (null to release.tag)
                        withContext(Dispatchers.Main) {
                            progress = progress + (tool to "Downloading ${asset.name} (${mb(asset.sizeBytes)})…")
                        }
                        val file =
                            ModsDownloader.download(activity, source, asset) { done ->
                                scope.launch { progress = progress + (tool to "Downloading ${asset.name}: ${mb(done)} of ${mb(asset.sizeBytes)}") }
                            }
                        file to release.tag
                    }
                }
            result.fold(
                onSuccess = { (file, tag) ->
                    when {
                        file == null -> {
                            progress = progress + (tool to "Release $tag has no file VictorLaunch can use. Open the releases page instead.")
                        }
                        source.kind == ModsAssetKind.APK -> {
                            note = runCatching { ModsDownloader.installApk(activity, file) }.getOrElse { it.message ?: "install failed" }
                            progress = progress + (tool to "${tool.title} $tag downloaded and checked. Confirm the install in Android's prompt.")
                        }
                        else -> {
                            val where = runCatching { ModsDownloader.saveModuleZip(activity, file) }.getOrElse { "app storage (${it.message})" }
                            savedZip = file
                            progress =
                                progress +
                                (tool to "${tool.title} $tag saved to $where. Open your root manager, then Modules → Install from storage, and reboot.")
                        }
                    }
                },
                onFailure = { e -> progress = progress + (tool to (e.message ?: "Download failed")) },
            )
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .pageInsets()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(title = "Mods", subtitle = "Vector-V, LSPatch-V, Geto and MMRL", onBack = onClose)
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mods tools", color = colors.onBackground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Off until you turn it on. These tools change other apps, so each one also has its own switch.",
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                }
                Switch(
                    checked = master,
                    onCheckedChange = { on ->
                        if (on) confirmMaster = true
                        else {
                            master = false
                            settings.setModsMasterEnabled(false)
                        }
                    },
                )
            }
            val installedTools = ModsCatalog.ALL.count { ModsCatalog.detectInstalled(it.tool, installed) }
            val rootKind = RootManagers.installedKind(installedRootManagers)
            Row(
                Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill(ModsSummary.installedLine(installedTools, ModsCatalog.ALL.size), if (installedTools > 0) PillTone.GOOD else PillTone.NEUTRAL)
                StatusPill(ModsScanLabel.pill(scan?.modules?.size, scanFailed), if (scanFailed) PillTone.WARN else PillTone.INFO)
                StatusPill(ModsSummary.rootLine(rootKind), if (rootKind != null) PillTone.GOOD else PillTone.NEUTRAL)
            }
            if (onOpenMyModules != null) {
                OutlinedButton(onClick = onOpenMyModules, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("  My modules")
                }
            }
        }
        ModificationCenterCard(
            settings = settings,
            activity = activity,
            installedToolPackages = installed,
            onNote = { note = it },
        )
        ModsCatalog.ALL.forEach { spec ->
            ToolCard(
                spec = spec,
                master = master,
                enabled = enabledMap[spec.tool] == true,
                installed = ModsCatalog.detectInstalled(spec.tool, installed),
                catalog = catalog,
                activity = activity,
                scan = scan,
                scanFailed = scanFailed,
                onRetryScan = { scanRun++ },
                progress = progress[spec.tool],
                rootZipReady = spec.tool == ModsTool.LSPOSED && savedZip != null,
                onDownload = { startDownload(it) },
                onRootInstall = {
                    val zip = savedZip ?: return@ToolCard
                    val staged = runCatching { ModsDownloader.stageForRoot(activity, zip) }.getOrNull()
                    if (staged == null) {
                        note = "Could not copy the zip into app storage"
                    } else {
                        pendingZipPath = staged
                        pendingRootInstall = RootManagers.installedKind(installedRootManagers) ?: RootModuleKind.MAGISK
                    }
                },
                rootManagerLaunch = RootManagers.launchIntent(activity, installedRootManagers),
                onToggle = { on ->
                    if (on) pendingTool = spec.tool
                    else {
                        settings.setModEnabled(spec.tool, false)
                        enabledMap = enabledMap + (spec.tool to false)
                    }
                },
                onNote = { note = it },
                onPickPatchedApk = {
                    patchedApkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                },
                onPickRootZip = { kind ->
                    pendingRootInstall = kind
                    moduleZipPicker.launch(arrayOf("application/zip", "*/*"))
                },
            )
        }
        val current = note
        if (current != null) {
            GlassCard(accent = colors.secondary) { Text(current, color = colors.secondary) }
        }
        if (confirmMaster) {
            AlertDialog(
                onDismissRequest = { confirmMaster = false },
                title = { Text("Enable Mods?") },
                text = {
                    Text(
                        "This unlocks LSPosed, LSPatch, Geto and MMRL controls. They can change other apps and the system. Each tool still needs its own switch. Full engines are not in this APK — stock apps are opened instead.",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmMaster = false
                            master = true
                            settings.setModsMasterEnabled(true)
                        },
                    ) { Text("Enable") }
                },
                dismissButton = { TextButton(onClick = { confirmMaster = false }) { Text("Cancel") } },
            )
        }
        val tool = pendingTool
        if (tool != null) {
            val spec = ModsCatalog.spec(tool)
            AlertDialog(
                onDismissRequest = { pendingTool = null },
                title = { Text("Enable ${spec.tool.title}?") },
                text = { Text(spec.risks) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            settings.setModEnabled(tool, true)
                            enabledMap = enabledMap + (tool to true)
                            pendingTool = null
                        },
                    ) { Text("Enable") }
                },
                dismissButton = { TextButton(onClick = { pendingTool = null }) { Text("Cancel") } },
            )
        }
        val kind = pendingRootInstall
        val zip = pendingZipPath
        if (kind != null && zip != null) {
            AlertDialog(
                onDismissRequest = {
                    pendingRootInstall = null
                    pendingZipPath = null
                },
                title = { Text("Install ${kind.title} module?") },
                text = {
                    Text(
                        "This runs ${kind.title} against $zip as ADB/root via Shizuku. A bad zip can bootloop. This does not auto-run; confirm only if you trust the file.",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            note = VictorLaunchApp.instance.privileged.installRootModule(kind, zip).detail
                            pendingRootInstall = null
                            pendingZipPath = null
                        },
                    ) { Text("Install") }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            pendingRootInstall = null
                            pendingZipPath = null
                        },
                    ) { Text("Cancel") }
                },
            )
        }
    }
}

@Composable
private fun ToolCard(
    spec: ModsToolSpec,
    master: Boolean,
    enabled: Boolean,
    installed: Boolean,
    catalog: AppCatalog,
    activity: Activity,
    scan: XposedScan?,
    scanFailed: Boolean,
    onRetryScan: () -> Unit,
    progress: String?,
    rootZipReady: Boolean,
    onDownload: (ModsSource) -> Unit,
    onRootInstall: () -> Unit,
    rootManagerLaunch: Intent?,
    onToggle: (Boolean) -> Unit,
    onNote: (String) -> Unit,
    onPickPatchedApk: () -> Unit,
    onPickRootZip: (RootModuleKind) -> Unit,
) {
    val colors = LocalFleetColors.current
    val gated = ModsGate.canUse(master, enabled)
    val sources = remember(spec.tool) { ModsDownloads.sources(spec.tool) }
    var sourceIndex by remember(spec.tool) { mutableStateOf(0) }
    val source = sources[sourceIndex.coerceIn(0, sources.lastIndex)]
    var showCompat by remember(spec.tool) { mutableStateOf(false) }
    var showActions by remember(spec.tool) { mutableStateOf(false) }
    var showAbout by remember(spec.tool) { mutableStateOf(false) }
    var showWhat by remember(spec.tool) { mutableStateOf(!installed) }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(toolIcon(spec.tool), if (installed) colors.primary else colors.muted)
            Column(Modifier.weight(1f)) {
                Text(cardTitle(spec.tool), color = colors.onBackground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(toolTagline(spec.tool), color = colors.muted, fontSize = 13.sp)
            }
            Switch(checked = enabled, enabled = master, onCheckedChange = onToggle)
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusPill(if (installed) "Installed" else "Not installed", if (installed) PillTone.GOOD else PillTone.NEUTRAL)
            if (spec.tool == ModsTool.LSPOSED || spec.tool == ModsTool.LSPATCH) {
                val count = scan?.modules?.size
                StatusPill(ModsScanLabel.pill(count, scanFailed), if (scanFailed) PillTone.WARN else PillTone.INFO)
            }
        }
        if (scanFailed && (spec.tool == ModsTool.LSPOSED || spec.tool == ModsTool.LSPATCH)) {
            TextButton(onClick = onRetryScan) { Text("Check modules again", color = colors.primary, fontSize = 13.sp) }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (installed) {
                Button(
                    onClick = {
                        val launch = ModsIntents.firstInstalledLauncher(activity, spec.tool)
                        if (launch != null) activity.startActivity(launch) else onNote("${cardTitle(spec.tool)} has no screen to open")
                    },
                ) { Text("Open") }
                OutlinedButton(onClick = { onDownload(source) }) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("  Get latest")
                }
            } else {
                Button(onClick = { onDownload(source) }) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(if (source.kind == ModsAssetKind.APK) "  Download" else "  Download zip")
                }
            }
        }
        if (sources.size > 1) {
            TextButton(onClick = { sourceIndex = (sourceIndex + 1) % sources.size }) {
                Text("From: ${source.label} · tap to switch", color = colors.muted, fontSize = 12.sp)
            }
        }
        if (progress != null) {
            Text(progress, color = colors.secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            if (progress.contains("releases page")) {
                TextButton(onClick = { openUrl(activity, source.releasesPage) }) { Text("Open the releases page", color = colors.primary) }
            }
        }
        if (spec.tool == ModsTool.LSPOSED && rootZipReady) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                if (rootManagerLaunch != null) {
                    OutlinedButton(onClick = { activity.startActivity(rootManagerLaunch) }) { Text("Open root manager") }
                }
                OutlinedButton(onClick = onRootInstall) { Text("Install with root") }
            }
        }
        Expander("About, needs and risks", showWhat) { showWhat = !showWhat }
        if (showWhat) {
            Text(spec.about, color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            if (spec.goodFor.isNotEmpty()) {
                Text("Good for", color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
                spec.goodFor.forEach { line ->
                    Text("• $line", color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (spec.needs.isNotBlank()) {
                Text("Needs", color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
                Text(spec.needs, color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Text("Risks", color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
            Text(spec.risks, color = colors.stale, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            TextButton(onClick = { showAbout = !showAbout }) {
                Text(if (showAbout) "Hide how VictorLaunch uses it" else "How VictorLaunch uses it", color = colors.primary, fontSize = 12.sp)
            }
            if (showAbout) {
                Text("With root: ${spec.rootPath}", color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                Text("Without root: ${spec.nonRootPath}", color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Text("${spec.tool.license} · ${spec.tool.upstream}", color = colors.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
        if (spec.tool == ModsTool.LSPOSED || spec.tool == ModsTool.LSPATCH) {
            Expander("Compatibility", showCompat) { showCompat = !showCompat }
            if (showCompat) CompatibilityList(spec.tool, scan, scanFailed)
        }
        Expander("More actions", showActions) { showActions = !showActions }
        if (showActions) {
            ToolActions(spec, gated, catalog, activity, onNote, onPickPatchedApk, onPickRootZip)
        }
    }
}

@Composable
private fun ToolActions(
    spec: ModsToolSpec,
    gated: Boolean,
    catalog: AppCatalog,
    activity: Activity,
    onNote: (String) -> Unit,
    onPickPatchedApk: () -> Unit,
    onPickRootZip: (RootModuleKind) -> Unit,
) {
    when (spec.tool) {
        ModsTool.LSPOSED -> {
            OutlinedButton(
                onClick = {
                    if (!gated) {
                        onNote("Enable Mods and LSPosed first")
                        return@OutlinedButton
                    }
                    val listed = VictorLaunchApp.instance.privileged.listAdbModules()
                    val detected = ModsCatalog.detectLsposedModules(listed.detail.split('\n', ' ', '\t'))
                    onNote(
                        "ADB modules (Shizuku/root): ${listed.detail}. LSPosed dir ${if (detected) "detected" else "not detected"}. Module/scope UI stays in the stock manager.",
                    )
                },
                modifier = Modifier.padding(top = 4.dp),
            ) { Text("Detect LSPosed / list modules (privileged)") }
        }
        ModsTool.LSPATCH -> {
            var target by remember { mutableStateOf(catalog.personal().firstOrNull()?.packageName ?: "com.android.settings") }
            Text("Target package: $target", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            catalog.personal().take(8).forEach { app ->
                TextButton(onClick = { target = app.packageName }) {
                    Text(app.label, color = if (app.packageName == target) Cyan else Muted, fontSize = 12.sp)
                }
            }
            OutlinedButton(
                onClick = {
                    if (!gated) {
                        onNote("Enable Mods and LSPatch first")
                        return@OutlinedButton
                    }
                    val req = LspatchRequest(target, listOf("org.lsposed.manager"))
                    val err = req.validate()
                    if (err != null) {
                        onNote(err)
                        return@OutlinedButton
                    }
                    val path = VictorLaunchApp.instance.privileged.packagePath(req.targetPackage)
                    onNote(
                        "LSPatch rewriter is not embedded. ${path.detail}. Open stock LSPatch to patch, then use Install patched APK so Android asks you to confirm.",
                    )
                    ModsIntents.firstInstalledLauncher(activity, ModsTool.LSPATCH)?.let { activity.startActivity(it) }
                },
                modifier = Modifier.padding(top = 4.dp),
            ) { Text("Resolve APK path + open LSPatch") }
            OutlinedButton(
                onClick = {
                    if (!gated) {
                        onNote("Enable Mods and LSPatch first")
                        return@OutlinedButton
                    }
                    onPickPatchedApk()
                },
                modifier = Modifier.padding(top = 4.dp),
            ) { Text("Install patched APK (you confirm)") }
            OutlinedButton(
                onClick = {
                    activity.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).setData(
                            Uri.parse("package:${activity.packageName}"),
                        ),
                    )
                },
                modifier = Modifier.padding(top = 4.dp),
            ) { Text("Unknown-sources permission") }
        }
        ModsTool.GETO -> {
            OutlinedButton(
                onClick = {
                    if (!gated) {
                        onNote("Enable Mods and Geto first")
                        return@OutlinedButton
                    }
                    val req = GetoGrantRequest()
                    val err = req.validate()
                    if (err != null) {
                        onNote(err)
                        return@OutlinedButton
                    }
                    val granted = VictorLaunchApp.instance.privileged.grantWriteSecureSettings(req.packageName)
                    onNote("WRITE_SECURE_SETTINGS: ${granted.detail}")
                    ModsIntents.firstInstalledLauncher(activity, ModsTool.GETO)?.let { activity.startActivity(it) }
                },
                modifier = Modifier.padding(top = 4.dp),
            ) { Text("Grant WRITE_SECURE_SETTINGS (Shizuku/root)") }
        }
        ModsTool.MMRL -> {
            ModsCatalog.MMRL_READONLY_REPOS.forEach { repo ->
                Text("· $repo", color = Muted, fontSize = 12.sp)
            }
            Text(
                "Names only: VictorLaunch does not fetch module zips from these repos. Use MMRL for that.",
                color = Muted,
                fontSize = 11.sp,
            )
            RootModuleKind.entries.forEach { kind ->
                OutlinedButton(
                    onClick = {
                        if (!gated) {
                            onNote("Enable Mods and MMRL first")
                            return@OutlinedButton
                        }
                        onPickRootZip(kind)
                    },
                    modifier = Modifier.padding(top = 4.dp),
                ) { Text("Install zip via ${kind.title} (confirm)") }
            }
        }
    }
}

private fun copyZipForRootInstall(activity: Activity, uri: Uri): String? {
    val dir = activity.getExternalFilesDir("mods") ?: activity.filesDir
    if (!dir.exists() && !dir.mkdirs()) return null
    val dest = File(dir, "module.zip")
    return try {
        activity.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { input.copyTo(it) }
        } ?: return null
        dest.absolutePath
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun Expander(label: String, open: Boolean, onToggle: () -> Unit) {
    val colors = LocalFleetColors.current
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clickable(onClick = onToggle).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = colors.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Icon(
            if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = if (open) "Hide $label" else "Show $label",
            tint = colors.primary,
        )
    }
}

/** Which modules and apps work with LSPosed or LSPatch on this phone. */
@Composable
private fun CompatibilityList(tool: ModsTool, scan: XposedScan?, failed: Boolean) {
    val colors = LocalFleetColors.current
    if (scan == null) {
        Text(if (failed) "Could not read your installed apps. Tap Check modules again." else "Checking installed apps…", color = colors.muted, fontSize = 13.sp)
        return
    }
    val fits = scan.modules.associateWith { XposedCompat.moduleFit(it, scan.systemPackages) }
    val shown = if (tool == ModsTool.LSPATCH) fits.filterValues { it == ModuleFit.BOTH }.keys.toList() else scan.modules
    Text(
        if (tool == ModsTool.LSPATCH) "Modules that work without root" else "Modules on this phone",
        color = colors.onBackground,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
    )
    if (shown.isEmpty()) {
        Text(
            if (scan.modules.isEmpty()) "No Xposed modules are installed. Modules are apps: install one, then come back."
            else "None of your modules work without root; they hook system apps.",
            color = colors.muted,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
    shown.forEach { module ->
        val fit = fits.getValue(module)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PackageIcon(module.packageName, module.label, size = 32.dp)
            Column(Modifier.weight(1f)) {
                Text(module.label, color = colors.onBackground, fontSize = 14.sp)
                val targets = XposedCompat.installedScope(module, scan.installed)
                val line =
                    when {
                        targets.isEmpty() -> fit.label
                        targets.size <= 3 -> fit.label + " · " + targets.joinToString(", ")
                        else -> fit.label + " · " + targets.take(3).joinToString(", ") + " +" + (targets.size - 3)
                    }
                Text(line, color = colors.muted, fontSize = 12.sp, maxLines = 2)
            }
            StatusPill(
                when (fit) {
                    ModuleFit.BOTH -> "Both"
                    ModuleFit.LSPOSED_ONLY -> "Root"
                    ModuleFit.NEEDS_NEWER -> "Too new"
                },
                when (fit) {
                    ModuleFit.BOTH -> PillTone.GOOD
                    ModuleFit.LSPOSED_ONLY -> PillTone.INFO
                    ModuleFit.NEEDS_NEWER -> PillTone.WARN
                },
            )
        }
    }
    if (tool == ModsTool.LSPATCH) {
        val byFit = scan.apps.groupBy { XposedCompat.patchFit(it) }
        var filter by remember { mutableStateOf(PatchFit.PATCHABLE) }
        Text("Apps", color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PatchFit.entries.forEach { fit ->
                FilterChip(
                    selected = filter == fit,
                    onClick = { filter = fit },
                    label = { Text("${fit.label} (${byFit[fit].orEmpty().size})", fontSize = 12.sp) },
                )
            }
        }
        val list = byFit[filter].orEmpty()
        if (list.isEmpty()) Text("None.", color = colors.muted, fontSize = 13.sp)
        list.take(40).forEach { app ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PackageIcon(app.packageName, app.label, size = 28.dp)
                Text(app.label, color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.weight(1f))
            }
        }
        if (list.size > 40) Text("and ${list.size - 40} more", color = colors.muted, fontSize = 12.sp)
    }
}

private fun toolIcon(tool: ModsTool): ImageVector =
    when (tool) {
        ModsTool.LSPOSED -> Icons.Outlined.Layers
        ModsTool.LSPATCH -> Icons.Outlined.Build
        ModsTool.GETO -> Icons.Outlined.Tune
        ModsTool.MMRL -> Icons.Outlined.Inventory2
    }

/** The card's name. LSPosed shows as the user's fork name, Vector-V. */
private fun cardTitle(tool: ModsTool): String =
    when (tool) {
        ModsTool.LSPOSED -> "Vector-V (LSPosed)"
        ModsTool.LSPATCH -> "LSPatch-V"
        else -> tool.title
    }

private fun toolTagline(tool: ModsTool): String =
    when (tool) {
        ModsTool.LSPOSED -> "Xposed modules for the whole phone. Needs root with Zygisk."
        ModsTool.LSPATCH -> "Xposed modules inside one app, no root. Re-signs that app."
        ModsTool.GETO -> "Per-app system settings, such as hiding developer options."
        ModsTool.MMRL -> "Browse and install Magisk, KernelSU and APatch modules."
    }

private fun mb(bytes: Long): String = if (bytes <= 0) "? MB" else "%.1f MB".format(bytes / 1_048_576.0)

private fun openUrl(activity: Activity, url: String) {
    try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: android.content.ActivityNotFoundException) {
        // No browser; nothing to open.
    }
}

/** Root managers that can install a module zip from storage. */
@Composable
private fun ModificationCenterCard(
    settings: AppSettings,
    activity: Activity,
    installedToolPackages: Set<String>,
    onNote: (String) -> Unit,
) {
    val colors = LocalFleetColors.current
    val extraPins = remember { settings.themeExtraPins() }
    // Read-only PackageManager + signing-cert check. Never requests root.
    val victorRoot = remember(extraPins) { VictorRootInspector.inspect(activity.packageManager, extraPins) }
    val store = remember { ModificationCenterStore(activity) }
    val bootCount = remember { ModificationCenterStore.currentBootCount(activity) }
    var statusView by remember {
        mutableStateOf(
            ModificationCenter.evaluateFrameworkStatus(
                snapshot = store.readSnapshot(),
                nowMs = System.currentTimeMillis(),
                currentBootCount = bootCount,
            ),
        )
    }
    var showRoutes by remember { mutableStateOf(false) }
    val allInstalled = remember(installedToolPackages, victorRoot) {
        if (victorRoot.state != VictorRootInstallState.ABSENT) installedToolPackages + ModificationCenter.VICTORROOT_PACKAGE
        else installedToolPackages
    }
    val systemPlan = remember(allInstalled, victorRoot) {
        ModificationCenter.planRoute(ModificationRoute.SYSTEM_VECTOR_V, Build.VERSION.SDK_INT, allInstalled, victorRoot)
    }
    val rootlessPlan = remember(allInstalled, victorRoot) {
        ModificationCenter.planRoute(ModificationRoute.ROOTLESS_LSPATCH_V, Build.VERSION.SDK_INT, allInstalled, victorRoot)
    }
    val vrTone =
        when (victorRoot.state) {
            VictorRootInstallState.VERIFIED -> PillTone.GOOD
            VictorRootInstallState.ABSENT -> PillTone.NEUTRAL
            VictorRootInstallState.OUTDATED, VictorRootInstallState.MISMATCHED -> PillTone.WARN
        }
    val statusLine =
        if (statusView.isUnknown) {
            "Framework status: ${statusView.displayStatus} (${statusView.reason})"
        } else {
            val whenText = statusView.verifiedAtMs?.let { ModificationCenterStore.formatTimestamp(it) } ?: ""
            "Framework status: ${statusView.displayStatus} · verified $whenText"
        }

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Modification Center", color = colors.onBackground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Optional VictorRoot handoff & route guide", color = colors.muted, fontSize = 12.sp)
            }
            StatusPill(victorRoot.statusLabel(), vrTone)
        }
        Text(victorRoot.detailLine(), color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Text(statusLine, color = colors.onBackground, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Row(
            Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = {
                statusView =
                    VictorRootInspector.refreshInstalledEvidence(
                        pm = activity.packageManager,
                        store = store,
                        nowMs = System.currentTimeMillis(),
                        bootCount = bootCount,
                    )
                onNote("Framework status checked without requesting root.")
            }) { Text("Refresh status") }
            if (victorRoot.canHandOff) {
                Button(onClick = {
                    val launch = ModsIntents.launch(activity, ModificationCenter.VICTORROOT_PACKAGE)
                    if (launch != null) activity.startActivity(launch)
                    else onNote("VictorRoot has no launchable activity.")
                }) { Text("Open VictorRoot") }
            }
        }
        Expander("Route guidance (Vector-V vs LSPatch-V)", showRoutes) { showRoutes = !showRoutes }
        if (showRoutes) {
            listOf(systemPlan, rootlessPlan).forEach { plan ->
                Column(Modifier.padding(top = 6.dp)) {
                    Text(plan.route.title, color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(plan.guidance, color = colors.muted, fontSize = 12.sp)
                    OutlinedButton(
                        enabled = plan.supportedByApi,
                        onClick = {
                            val target = plan.targetPackage
                            val intent = target?.let { ModsIntents.launch(activity, it) }
                            if (intent != null) {
                                activity.startActivity(intent)
                            } else {
                                onNote(plan.targetLabel + ": " + plan.guidance)
                            }
                        },
                        modifier = Modifier.padding(top = 4.dp),
                    ) { Text(plan.targetLabel) }
                }
            }
            Text(
                "Approval, APK signing and recovery stay in the manager. Geto and MMRL controls stay independent below.",
                color = colors.muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
internal object RootManagers {
    val PACKAGES: Map<String, RootModuleKind> =
        linkedMapOf(
            "com.topjohnwu.magisk" to RootModuleKind.MAGISK,
            "me.weishu.kernelsu" to RootModuleKind.KERNELSU,
            "me.bmax.apatch" to RootModuleKind.APATCH,
            "com.dergoogler.mmrl" to RootModuleKind.MAGISK,
        )

    fun installedKind(installed: Set<String>): RootModuleKind? = PACKAGES.entries.firstOrNull { it.key in installed && it.key != "com.dergoogler.mmrl" }?.value

    fun launchIntent(activity: Activity, installed: Set<String>): Intent? =
        PACKAGES.keys.firstOrNull { it in installed }?.let { ModsIntents.launch(activity, it) }
}
