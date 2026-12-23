package com.victorious.launch.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.launcher.AppCategory
import com.victorious.launch.theme.LocalFleetColors

/** Bumped when the user moves an app to another category, so the app list is read again. */
object CategoryEdits {
    var rev by mutableIntStateOf(0)
}

/**
 * Picks the drawer category for one app. "Automatic" removes the user's pick. Fleet is not
 * offered: an app is in Fleet only when it is a fleet app.
 */
@Composable
fun CategoryPickerDialog(app: LaunchableApp, onDismiss: () -> Unit) {
    val colors = LocalFleetColors.current
    val settings = remember { runCatching { VictorLaunchApp.instance.settings }.getOrNull() }
    val current = remember(app.packageName) { settings?.categoryOverrides()?.get(app.packageName) }
    fun pick(category: AppCategory?) {
        settings?.setCategoryOverride(app.packageName, category)
        CategoryEdits.rev++
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move ${app.label} to") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Option(if (current == null) "Automatic (${app.category.title})" else "Automatic", current == null) { pick(null) }
                AppCategory.entries.filter { it != AppCategory.FLEET }.forEach { cat ->
                    Option(cat.title, current == cat) { pick(cat) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = colors.primary) } },
        containerColor = colors.surface,
        titleContentColor = colors.onBackground,
        textContentColor = colors.onBackground,
    )
}

@Composable
private fun Option(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, modifier = Modifier.padding(start = 4.dp))
    }
}
