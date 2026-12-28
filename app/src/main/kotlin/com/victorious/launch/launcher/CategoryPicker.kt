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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.launcher.DrawerModel
import com.victorious.launch.core.launcher.DrawerTab
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.launcher.AppCategory
import com.victorious.launch.theme.LocalFleetColors

/** Bumped when the user moves an app to another category, so the app list is read again. */
object CategoryEdits {
    var rev by mutableIntStateOf(0)
}

/**
 * Puts one app into your own categories (as many as you like, or a new one you name here) and
 * picks the drawer category it is sorted into. "Automatic" removes the user's pick. Fleet is not
 * offered: an app is in Fleet only when it is a fleet app.
 */
@Composable
fun CategoryPickerDialog(app: LaunchableApp, onDismiss: () -> Unit) {
    val colors = LocalFleetColors.current
    val settings = remember { runCatching { VictorLaunchApp.instance.settings }.getOrNull() }
    val current = remember(app.packageName) { settings?.categoryOverrides()?.get(app.packageName) }
    var mine by remember { mutableStateOf(settings?.drawerTabs().orEmpty()) }
    var newName by remember { mutableStateOf("") }
    fun saveMine(next: List<DrawerTab>) {
        settings?.setDrawerTabs(next)
        mine = next
        CategoryEdits.rev++
    }
    fun pick(category: AppCategory?) {
        settings?.setCategoryOverride(app.packageName, category)
        CategoryEdits.rev++
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Categories for ${app.label}") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                Text("Your categories", color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (mine.isEmpty()) {
                    Text("None yet. Name one below.", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
                }
                mine.forEach { t ->
                    val inIt = app.packageName in t.packages
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = inIt, role = Role.Checkbox) { saveMine(DrawerModel.toggleMembership(mine, t.id, app.packageName)) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = inIt, onCheckedChange = null)
                        Text(t.title, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(DrawerModel.MAX_TAB_TITLE) },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("New category, like Important", color = colors.muted) },
                        singleLine = true,
                    )
                    TextButton(
                        enabled = DrawerModel.cleanTabTitle(newName).isNotEmpty(),
                        onClick = {
                            val id = java.util.UUID.randomUUID().toString()
                            val added = DrawerModel.addTab(mine, id, newName)
                            saveMine(DrawerModel.toggleMembership(added, id, app.packageName))
                            newName = ""
                        },
                    ) { Text("Add", color = colors.primary) }
                }
                Text(
                    "Sorted into",
                    color = colors.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Option(if (current == null) "Automatic (${app.category.title})" else "Automatic", current == null) { pick(null) }
                DrawerModel.CHIP_ORDER.filter { it != AppCategory.FLEET }.forEach { cat ->
                    Option(cat.title, current == cat) { pick(cat) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = colors.primary) } },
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
