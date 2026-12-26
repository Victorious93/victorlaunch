package com.victorious.launch.settings

import com.victorious.launch.theme.LocalFleetColors
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.backup.FullBackupStore
import com.victorious.launch.core.backup.ConfigBackupDiff
import com.victorious.launch.core.backup.FullBackup
import com.victorious.launch.prefs.AppSettings

// Backup text follows the theme instead of fixed neon colours.
private val Muted: androidx.compose.ui.graphics.Color
    @Composable get() = LocalFleetColors.current.muted
private val Magenta: androidx.compose.ui.graphics.Color
    @Composable get() = LocalFleetColors.current.secondary

/**
 * Settings → Backup: back up everything to a zip and restore from one. The zip holds the layout,
 * drawer, launcher settings and widget looks ([FullBackup]); restoring always shows a preview
 * and a warning first, and keeps a copy of what's on the phone so it can be undone.
 */
@Composable
internal fun ZipBackupControls(
    activity: Activity,
    settings: AppSettings,
    onNote: (String) -> Unit,
    onApplied: () -> Unit,
) {
    var pending by remember { mutableStateOf<FullBackupStore.Pending?>(null) }
    var hasSafety by remember { mutableStateOf(FullBackupStore.hasSafetyCopy(activity)) }

    val create =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            try {
                FullBackupStore.export(activity, settings, uri)
                onNote("Saved a full backup zip")
            } catch (e: Exception) {
                onNote(e.message ?: "Backup failed")
            }
        }
    val open =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            try {
                pending = FullBackupStore.preview(activity, settings, uri)
            } catch (e: Exception) {
                onNote(e.message ?: "That zip can't be restored")
            }
        }

    Text("Full backup (zip)", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
    Text(
        "One zip with your home layout, dock, folders, drawer tabs and categories, icon edits, gestures, launcher settings and widget looks. No tokens, keys or pairing, and no switch that needs its own confirm.",
        color = Muted,
        fontSize = 12.sp,
    )
    OutlinedButton(
        onClick = { create.launch(FullBackup.fileName(System.currentTimeMillis())) },
        modifier = Modifier.padding(top = 8.dp),
    ) { Text("Back up everything to a zip…") }
    OutlinedButton(
        onClick = { open.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*")) },
        modifier = Modifier.padding(top = 8.dp),
    ) { Text("Restore from a zip…") }
    if (hasSafety) {
        TextButton(
            onClick = {
                try {
                    pending = FullBackupStore.previewLastSafetyCopy(activity, settings)
                    if (pending == null) onNote("No restore to undo")
                } catch (e: Exception) {
                    onNote(e.message ?: "The undo copy can't be read")
                }
            },
        ) { Text("Undo the last zip restore…") }
    }

    val p = pending ?: return
    AlertDialog(
        onDismissRequest = { pending = null },
        title = { Text(if (p.fromSafetyCopy) "Undo the last zip restore?" else "Restore this backup?") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    "This replaces your home layout, dock, folders and drawer setup with the backup's, and changes the settings listed below. A copy of what you have now is kept, so you can undo it from Settings → Backup.",
                    color = Magenta,
                    fontSize = 13.sp,
                )
                val made =
                    if (p.contents.createdAtMs > 0) {
                        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                            .format(java.util.Date(p.contents.createdAtMs))
                    } else {
                        "an unknown date"
                    }
                Text("Made $made" + (p.contents.appVersion.takeIf { it.isNotBlank() }?.let { " by VictorLaunch $it" } ?: ""), fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 8.dp))
                val incoming = p.report.preferences
                val layout =
                    if (incoming != null) ConfigBackupDiff.render(ConfigBackupDiff.of(settings.backupPreferences(), incoming), p.report.notes)
                    else p.report.notes.joinToString("\n")
                Text("Layout", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                Text(layout.ifBlank { "No change" }, fontSize = 12.sp)
                Text("Settings", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                Text(p.settingsChanges.joinToString("\n").ifBlank { "No change" }, fontSize = 12.sp)
                Text("Widgets", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                val widgetLines =
                    buildList {
                        if (p.plan.restyle.isNotEmpty()) add("${p.plan.restyle.size} widget look(s) restored")
                        if (p.plan.missing.isNotEmpty()) {
                            add(
                                "${p.plan.missing.size} widget(s) can't come back on this phone, so they're taken off home. Add them again from the home menu: " +
                                    p.missingLabels.distinct().joinToString(", "),
                            )
                        }
                    }
                Text(widgetLines.joinToString("\n").ifBlank { "No change" }, fontSize = 12.sp)
                if (p.contents.notes.isNotEmpty()) {
                    Text("Left out", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                    Text(p.contents.notes.joinToString("\n"), fontSize = 12.sp, color = Muted)
                }
                Text("External control stays off, and nothing here can turn on Mods, Network Monitor or DroidCommand full control.", fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 10.dp))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val ok = runCatching { FullBackupStore.apply(activity, settings, p) }.getOrDefault(false)
                    pending = null
                    hasSafety = FullBackupStore.hasSafetyCopy(activity)
                    if (ok) {
                        onApplied()
                        onNote(if (p.fromSafetyCopy) "Undid the last zip restore" else "Backup restored; external control stays off")
                    } else {
                        onNote("Couldn't keep a copy of your current setup, so nothing was changed")
                    }
                },
            ) { Text(if (p.fromSafetyCopy) "Undo" else "Replace and restore") }
        },
        dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
    )
}
