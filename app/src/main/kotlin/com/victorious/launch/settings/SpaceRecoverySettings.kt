package com.victorious.launch.settings

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.launcher.SpaceImportPreview
import com.victorious.launch.core.launcher.SpaceLayoutExport
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors

/** Largest layout export read from a picked file. */
private const val MAX_IMPORT_CHARS = SpaceLayoutExport.MAX_TEXT

/**
 * Settings → Setup & backup → VictorSpaces recovery: export Space layouts, preview and import one,
 * roll back to the last working layout, and leave Safe Mode after repeated startup failures.
 */
@Composable
fun SpaceRecoverySettings(activity: Activity, settings: AppSettings, onNote: (String) -> Unit) {
    val muted = LocalFleetColors.current.muted
    var rev by remember { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf<SpaceImportPreview.Ready?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    val hasKept = remember(rev) { settings.hasLastWorkingLayout() }
    val held = remember(rev) { settings.isLastWorkingHeld() }
    val safe = remember(rev) { settings.isSafeStartup() }

    fun exportText(): String? =
        try {
            settings.exportSpaceLayouts()
        } catch (e: Exception) {
            onNote("Could not export Space layouts: ${e.message ?: "refused"}")
            null
        }

    val createDocument =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val json = exportText() ?: return@rememberLauncherForActivityResult
            try {
                activity.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    ?: run {
                        onNote("Could not write file")
                        return@rememberLauncherForActivityResult
                    }
                onNote("Exported Space layouts (Personal and Developer)")
            } catch (e: Exception) {
                onNote(e.message ?: "export failed")
            }
        }
    val openDocument =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val text =
                try {
                    activity.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        val buf = CharArray(MAX_IMPORT_CHARS + 1)
                        var n = 0
                        while (n < buf.size) {
                            val r = reader.read(buf, n, buf.size - n)
                            if (r < 0) break
                            n += r
                        }
                        String(buf, 0, n)
                    }
                } catch (e: Exception) {
                    null
                }
            if (text == null) {
                onNote("Could not read file")
                return@rememberLauncherForActivityResult
            }
            when (val p = SpaceLayoutExport.preview(text)) {
                is SpaceImportPreview.Refused -> onNote(p.reason)
                is SpaceImportPreview.Ready -> {
                    preview = p
                    onNote("Check the preview, then import.")
                }
            }
        }

    Text(
        "Save the Personal and Developer home layouts (docks, pages, folders) to a file, or bring one back. " +
            "The file holds layouts only: no widgets, hidden or locked apps, PINs, pairing or keys.",
        color = muted,
        fontSize = 13.sp,
    )
    OutlinedButton(
        onClick = { createDocument.launch("victorlaunch-spaces.json") },
        modifier = Modifier.padding(top = 8.dp),
    ) { Text("Export Space layouts…") }
    OutlinedButton(
        onClick = {
            val json = exportText() ?: return@OutlinedButton
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(android.content.Intent.EXTRA_TEXT, json)
                putExtra(android.content.Intent.EXTRA_TITLE, "victorlaunch-spaces.json")
            }
            activity.startActivity(android.content.Intent.createChooser(send, "Export Space layouts"))
        },
        modifier = Modifier.padding(top = 8.dp),
    ) { Text("Share Space layouts…") }
    OutlinedButton(
        onClick = { openDocument.launch(arrayOf("application/json", "text/plain", "*/*")) },
        modifier = Modifier.padding(top = 8.dp),
    ) { Text("Import Space layouts (preview first)…") }
    OutlinedButton(
        enabled = hasKept,
        onClick = { confirmRestore = true },
        modifier = Modifier.padding(top = 8.dp),
    ) { Text(if (hasKept) "Restore last working layout" else "No last working layout kept yet") }
    if (held) {
        OutlinedButton(
            onClick = {
                settings.keepCurrentAsLastWorking()
                rev++
                onNote("Current Space layouts kept as the last working layout")
            },
            modifier = Modifier.padding(top = 8.dp),
        ) { Text("Keep current layouts as last working") }
    }
    if (safe) {
        OutlinedButton(
            onClick = {
                settings.setSafeStartupState(com.victorious.launch.core.launcher.SafeStartup.exitSafeMode(settings.safeStartupState()))
                rev++
                onNote("Left Safe Mode")
                activity.recreate()
            },
            modifier = Modifier.padding(top = 8.dp),
        ) { Text("Leave Safe Mode") }
    }
    Text(
        "Before an import, the layouts on the phone are kept as the last working layout, so you can roll back in one tap. " +
            "If Home fails to start ${com.victorious.launch.core.launcher.SafeStartup.THRESHOLD} times in a row, VictorLaunch opens in Safe Mode: " +
            "Personal Space, optional panels hidden, with a banner to restore the last working layout.",
        color = muted,
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 8.dp),
    )

    preview?.let { p ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text("Import these Space layouts?") },
            text = { Text(SpaceLayoutExport.previewLines(p).joinToString("\n")) },
            confirmButton = {
                TextButton(onClick = {
                    val ok = settings.applySpaceImport(p.spaces)
                    preview = null
                    rev++
                    onNote(if (ok) "Space layouts imported. Restore last working layout undoes it." else "Import failed; layouts unchanged")
                    if (ok) activity.recreate()
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text("Cancel") } },
        )
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore the last working layout?") },
            text = { Text("Personal and Developer go back to the kept layouts. The layouts showing now are kept instead, so you can undo this.") },
            confirmButton = {
                TextButton(onClick = {
                    val ok = settings.restoreLastWorkingLayout()
                    confirmRestore = false
                    rev++
                    onNote(if (ok) "Last working layout restored" else "The kept layout can't be read; nothing changed")
                    if (ok) activity.recreate()
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } },
        )
    }
}
