package com.victorious.launch.mods

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.GlassCard
import com.victorious.launch.ui.PackageIcon
import com.victorious.launch.ui.PillTone
import com.victorious.launch.ui.ScreenHeader
import com.victorious.launch.ui.StatusPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Every Xposed module on the phone, your own first, and root modules when a privileged listing
 * works. Reads only installed apps' manifests (same scan as Mods); nothing leaves the phone.
 */
@Composable
fun MyModulesScreen(
    activity: Activity,
    onOpenMods: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalFleetColors.current
    val scope = rememberCoroutineScope()
    var scan by remember { mutableStateOf<XposedScan?>(null) }
    var failed by remember { mutableStateOf(false) }
    var run by remember { mutableStateOf(0) }
    var yoursOnly by remember { mutableStateOf(false) }
    var rootModules by remember { mutableStateOf<List<String>?>(null) }
    var rootNote by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(run) {
        failed = false
        val result = withContext(Dispatchers.IO) { runCatching { XposedScanner.scan(activity.packageManager, activity.packageName) } }
        scan = result.getOrNull()
        failed = result.isFailure
    }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(title = "My modules", subtitle = "Xposed and root modules on this phone", onBack = onClose)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !yoursOnly, onClick = { yoursOnly = false }, label = { Text("All") })
            FilterChip(selected = yoursOnly, onClick = { yoursOnly = true }, label = { Text("Yours") })
        }
        GlassCard {
            Text("Xposed modules", color = colors.onBackground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Modules are apps. Vector-V (root) or LSPatch-V (no root) loads them; turn each on in that manager.",
                color = colors.muted,
                fontSize = 12.sp,
            )
            val current = scan
            when {
                failed -> {
                    Text("Could not read your installed apps.", color = colors.stale, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    TextButton(onClick = { run++ }) { Text("Try again", color = colors.primary) }
                }
                current == null -> Text("Checking installed apps…", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                else -> {
                    val shown = MyModules.order(current.modules, yoursOnly)
                    if (shown.isEmpty()) {
                        Text(
                            if (yoursOnly) "None of your own modules are installed. Your modules are the ones under com.victorious, ai.victorious or ai.droidcommand."
                            else "No Xposed modules are installed.",
                            color = colors.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    shown.forEach { module ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PackageIcon(module.packageName, module.label, size = 36.dp)
                            Column(Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(module.label, color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    if (MyModules.isYours(module.packageName)) StatusPill("Yours", PillTone.GOOD)
                                }
                                val desc = module.description?.takeIf { it.isNotBlank() } ?: module.packageName
                                Text(desc, color = colors.muted, fontSize = 12.sp, maxLines = 2)
                                if (module.scope.isNotEmpty()) {
                                    Text("Hooks: " + module.scope.take(4).joinToString(", ") + if (module.scope.size > 4) " +${module.scope.size - 4}" else "", color = colors.muted, fontSize = 11.sp)
                                }
                            }
                            TextButton(onClick = { openModule(activity, module.packageName) }) { Text("Open", color = colors.primary) }
                        }
                    }
                }
            }
        }
        GlassCard {
            Text("Root modules", color = colors.onBackground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Magisk, KernelSU and APatch modules live in /data/adb/modules, which only root can read. Listing needs Mods and Vector-V turned on.",
                color = colors.muted,
                fontSize = 12.sp,
            )
            // VictorRoot owns root modules: VictorLaunch only lists them and hands managing over.
            val victorRoot = remember {
                com.victorious.launch.fleet.FleetCapabilityResolver
                    .handoffPackage(activity, com.victorious.launch.core.fleet.FleetFeature.ROOT_MODULES)
            }
            if (victorRoot != null) {
                TextButton(onClick = {
                    activity.packageManager.getLaunchIntentForPackage(victorRoot)?.let {
                        runCatching { activity.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }) { Text("Manage in VictorRoot", color = colors.primary) }
            }
            val roots = rootModules
            if (roots != null) {
                if (roots.isEmpty()) Text("No root modules found.", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                roots.forEach { name ->
                    Text("• $name", color = colors.onBackground, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            rootNote?.let { Text(it, color = colors.secondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { VictorLaunchApp.instance.privileged.listAdbModules() }
                            val parsed = MyModules.parseRootModules(result.ok, result.detail)
                            rootModules = parsed
                            rootNote = if (parsed == null) "Could not list root modules: ${result.detail.take(160)}" else null
                        }
                    },
                ) { Text("List root modules") }
                TextButton(onClick = onOpenMods) { Text("Open Mods", color = colors.primary) }
            }
        }
    }
}

private fun openModule(activity: Activity, packageName: String) {
    val launch = activity.packageManager.getLaunchIntentForPackage(packageName)
    val intent =
        launch ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    try {
        activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: android.content.ActivityNotFoundException) {
        // Nothing can open it; leave the list as it is.
    }
}
