package com.victorious.launch.launcher

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.victorious.launch.core.launcher.SpacePanel
import com.victorious.launch.prefs.AppSettings

private val titles = linkedMapOf(
    SpacePanel.SEARCH to "Search",
    SpacePanel.SHELF to "Shelf",
    SpacePanel.DEVELOPER_TOOLS to "Developer tools",
)

@Composable
internal fun SpacePanelPicker(
    space: String,
    selected: Set<SpacePanel>,
    onSave: (Set<SpacePanel>) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$space shortcuts") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Choose buttons above the dock. Shelf holds one local note for this Space.")
                titles.forEach { (panel, title) ->
                    Row(Modifier.fillMaxWidth().toggleable(
                        value = panel in draft,
                        role = Role.Switch,
                        onValueChange = { checked -> draft = if (checked) draft + panel else draft - panel },
                    ), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f))
                        Switch(
                            checked = panel in draft,
                            onCheckedChange = null,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }) { Text("Apply shortcuts") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun SpacePanelRow(
    settings: AppSettings,
    selected: Set<SpacePanel>,
    onSearch: () -> Unit,
    onDeveloper: () -> Unit,
) {
    if (selected.isEmpty()) return
    var editing by remember(settings) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.Center) {
        titles.forEach { (panel, title) ->
            if (panel in selected) {
                TextButton(onClick = {
                    if (panel in settings.visiblePanels()) {
                        when (panel) {
                            SpacePanel.SEARCH -> onSearch()
                            SpacePanel.SHELF -> editing = true
                            SpacePanel.DEVELOPER_TOOLS -> onDeveloper()
                            else -> Unit
                        }
                    }
                }) { Text(title) }
            }
        }
    }
    if (editing && SpacePanel.SHELF in selected) {
        var note by remember { mutableStateOf(settings.shelfNote()) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Shelf note") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= AppSettings.SHELF_LIMIT) note = it },
                    label = { Text("Note for this Space") },
                    supportingText = { Text("${note.length} / ${AppSettings.SHELF_LIMIT} · On this device only") },
                    minLines = 3,
                    maxLines = 6,
                )
            },
            confirmButton = {
                TextButton(onClick = { if (settings.saveShelfNote(note)) editing = false }) {
                    Text(if (note.isBlank()) "Clear note" else "Save note")
                }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}
