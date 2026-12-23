package com.victorious.launch.perapp

import android.Manifest
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.perapp.PerAppSettings
import com.victorious.launch.dev.DevSettings
import com.victorious.launch.theme.LocalFleetColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Picks the settings VictorLaunch changes while one app is open. "As is" leaves a setting
 * alone. Changes save as you tap.
 */
@Composable
fun PerAppSettingsDialog(packageName: String, label: String, onDismiss: () -> Unit) {
    val colors = LocalFleetColors.current
    val context = LocalContext.current
    val settings = remember { VictorLaunchApp.instance.settings }
    var choices by remember(packageName) { mutableStateOf(settings.perAppProfiles()[packageName].orEmpty()) }
    var allowed by remember { mutableStateOf(PerAppRunner.canWrite(context)) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun pick(id: String, value: String?) {
        settings.setPerAppChoice(packageName, id, value)
        choices = settings.perAppProfiles()[packageName].orEmpty()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("While $label is open") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "VictorLaunch changes these when you open $label from VictorLaunch and puts them back when you come home. " +
                        "If you switch straight to another app from Recents, they stay changed until you come home.",
                    color = colors.muted,
                    fontSize = 13.sp,
                )
                if (!allowed) {
                    Text(
                        "VictorLaunch needs permission to change system settings first. Grant it once with Shizuku; it stays granted after a reboot.",
                        color = colors.danger,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val r = withContext(Dispatchers.IO) {
                                    DevSettings(context, settings).grantToSelf(Manifest.permission.WRITE_SECURE_SETTINGS)
                                }
                                allowed = PerAppRunner.canWrite(context)
                                note = if (allowed) "Permission granted" else "Couldn't grant it: ${r.detail}"
                            }
                        },
                        modifier = Modifier.padding(top = 6.dp),
                    ) { Text("Grant with Shizuku") }
                }
                note?.let { Text(it, color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
                PerAppSettings.ALL.forEach { s ->
                    val picked = choices[s.id]
                    Text(s.title, color = colors.onBackground, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
                    Text(s.summary, color = colors.muted, fontSize = 12.sp)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(selected = picked == null, onClick = { pick(s.id, null) }, label = { Text("As is", fontSize = 12.sp) })
                        s.options.forEach { o ->
                            FilterChip(selected = picked == o.value, onClick = { pick(s.id, o.value) }, label = { Text(o.label, fontSize = 12.sp) })
                        }
                    }
                    val warn = s.warning
                    if (picked != null && warn != null && picked == "0") {
                        Text(warn, color = colors.stale, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = colors.primary) } },
        containerColor = colors.surface,
        titleContentColor = colors.onBackground,
        textContentColor = colors.onBackground,
    )
}

/** Body of Settings → Safety & power → Settings per app: permission, the apps set up, and a way back. */
@Composable
fun PerAppSettingsSummary() {
    val colors = LocalFleetColors.current
    val context = LocalContext.current
    val settings = remember { VictorLaunchApp.instance.settings }
    var tick by remember { mutableStateOf(0) }
    val profiles = remember(tick) { settings.perAppProfiles() }
    val pending = remember(tick) { PerAppRunner.pendingPackage(settings) }
    var allowed by remember { mutableStateOf(PerAppRunner.canWrite(context)) }
    var note by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun labelOf(pkg: String): String =
        try {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            pkg
        }

    editing?.let { pkg -> PerAppSettingsDialog(pkg, labelOf(pkg)) { editing = null; tick++ } }

    Text(
        "Change settings like developer options or animation speed only while one app is open, and have them put back when you come home. Set it up from an app's long-press menu: Settings while open.",
        color = colors.muted,
        fontSize = 13.sp,
    )
    Text(
        if (allowed) "Permission: granted" else "Permission: not granted yet",
        color = if (allowed) colors.primary else colors.danger,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 8.dp),
    )
    if (!allowed) {
        Button(
            onClick = {
                scope.launch {
                    val r = withContext(Dispatchers.IO) { DevSettings(context, settings).grantToSelf(Manifest.permission.WRITE_SECURE_SETTINGS) }
                    allowed = PerAppRunner.canWrite(context)
                    note = if (allowed) "Permission granted" else "Couldn't grant it: ${r.detail}"
                }
            },
            modifier = Modifier.padding(top = 6.dp),
        ) { Text("Grant with Shizuku") }
    }
    if (profiles.isEmpty()) {
        Text("No apps set up yet.", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
    profiles.forEach { (pkg, choices) ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(labelOf(pkg), color = colors.onBackground, fontWeight = FontWeight.SemiBold)
                Text(PerAppSettings.describe(choices), color = colors.muted, fontSize = 12.sp)
            }
            TextButton(onClick = { editing = pkg }) { Text("Edit", color = colors.primary) }
            TextButton(onClick = { settings.clearPerApp(pkg); tick++ }) { Text("Clear", color = colors.danger) }
        }
    }
    if (pending != null) {
        Text(
            "Settings changed for ${labelOf(pending)} haven't been put back yet.",
            color = colors.stale,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
        Button(
            onClick = {
                scope.launch {
                    val n = withContext(Dispatchers.IO) { PerAppRunner.restore(context, settings) }
                    note = if (PerAppRunner.pendingPackage(settings) == null) "Put back $n setting${if (n == 1) "" else "s"}" else "Couldn't put them back without the permission"
                    tick++
                }
            },
            modifier = Modifier.padding(top = 6.dp),
        ) { Text("Put them back now") }
    }
    note?.let { Text(it, color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
}
