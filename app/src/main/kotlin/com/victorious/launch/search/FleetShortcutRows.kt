package com.victorious.launch.search

import android.app.Activity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.launcher.FleetShortcuts
import com.victorious.launch.launcher.GestureActions
import com.victorious.launch.theme.LocalFleetColors

/** "terminal", "shell", "toolbox" in drawer search: opens VictorSuite's terminal or DroidCommand's toolbox on tap. */
@Composable
fun FleetShortcutRows(query: String, activity: Activity) {
    val hits = remember(query) { FleetShortcuts.search(query) }
    if (hits.isEmpty()) return
    val colors = LocalFleetColors.current
    Column {
        hits.forEach { s ->
            TextButton(onClick = { GestureActions.openFleetShortcut(activity, s) }) {
                Text("Open ${s.label}", color = colors.onBackground, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}
