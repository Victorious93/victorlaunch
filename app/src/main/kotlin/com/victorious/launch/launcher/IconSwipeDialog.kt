package com.victorious.launch.launcher

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.IconSwipes
import com.victorious.launch.theme.LocalFleetColors

/** Picks what a swipe up on one home icon does. "None" clears it. */
@Composable
fun IconSwipeDialog(
    target: LaunchableApp,
    current: GestureBinding?,
    apps: List<LaunchableApp>,
    onDismiss: () -> Unit,
    onSave: (GestureBinding) -> Unit,
) {
    val colors = LocalFleetColors.current
    var pickingApp by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Swipe up on ${target.label}") },
        text = {
            if (!pickingApp) {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(IconSwipes.ACTIONS, key = { it.name }) { a ->
                        val selected = (current?.action ?: GestureAction.NOOP) == a
                        val label =
                            if (a == GestureAction.LAUNCH_APP && current?.action == a) {
                                val name = apps.firstOrNull { it.packageName == current.packageName }?.label ?: current.packageName
                                "Launch app: $name"
                            } else {
                                a.label
                            }
                        TextButton(onClick = {
                            if (a == GestureAction.LAUNCH_APP) pickingApp = true else onSave(GestureBinding(a))
                        }) {
                            Text(if (selected) "● $label" else "○ $label", color = if (selected) colors.primary else colors.onBackground)
                        }
                    }
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(apps.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }, key = { it.packageName }) { app ->
                        TextButton(onClick = { onSave(GestureBinding(GestureAction.LAUNCH_APP, app.packageName)) }) {
                            Text(app.label, color = colors.onBackground)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (pickingApp) pickingApp = false else onDismiss() }) {
                Text(if (pickingApp) "Back" else "Close", color = colors.muted)
            }
        },
    )
}
