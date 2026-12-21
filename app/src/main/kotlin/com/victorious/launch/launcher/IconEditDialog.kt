package com.victorious.launch.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.launcher.IconOverride
import com.victorious.launch.core.launcher.IconOverrides
import com.victorious.launch.core.theme.FleetIconStyle
import com.victorious.launch.theme.LocalFleetColors

/**
 * Nova-style "Edit" for one app: a custom label, and an icon picked from any installed icon pack.
 * Changes apply everywhere the app shows (home, dock, drawer, folders). Reset clears both.
 */
@Composable
fun IconEditDialog(
    app: LaunchableApp,
    current: IconOverride?,
    iconPack: IconPackManager,
    onDismiss: () -> Unit,
) {
    val colors = LocalFleetColors.current
    val settings = VictorLaunchApp.instance.settings
    var label by remember { mutableStateOf(current?.label.orEmpty()) }
    var pack by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("") }
    val packs = remember { iconPack.installedPacks() }
    fun save(icon: Pair<String, String>?, keepIcon: Boolean) {
        val o =
            IconOverride(
                packPackage = if (keepIcon) current?.packPackage else icon?.first,
                drawable = if (keepIcon) current?.drawable else icon?.second,
                label = label,
            )
        IconOverrideStore.set(settings, app.packageName, o)
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${app.label}") },
        text = {
            Column {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(IconOverrides.MAX_LABEL) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Label (blank keeps \"${app.label}\")") },
                )
                val p = pack
                if (p == null) {
                    Text("Icon", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
                    if (current?.hasIcon == true) {
                        Text("Using an icon from ${current.packPackage}", color = colors.primary, fontSize = 12.sp)
                    }
                    if (packs.isEmpty()) {
                        Text("No ADW/GO/Nova icon packs installed.", color = colors.muted, fontSize = 12.sp)
                    }
                    LazyColumn(Modifier.heightIn(max = 240.dp)) {
                        items(packs, key = { it.packageName }) { ip ->
                            TextButton(onClick = {
                                pack = ip.packageName
                                filter = app.label.lowercase().filter { it.isLetterOrDigit() }.take(12)
                            }) { Text("Pick from ${ip.label}…", color = colors.onBackground) }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        label = { Text("Find an icon") },
                    )
                    val names = remember(p, filter) { IconOverrides.filterDrawables(iconPack.drawableNames(p), filter, limit = 120) }
                    if (names.isEmpty()) {
                        Text("No icons match. Clear the box to see all.", color = colors.muted, fontSize = 12.sp)
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(names, key = { it }) { name ->
                            val bmp =
                                remember(p, name) {
                                    iconPack.loadDrawable(p, name)?.toThemedImageBitmap(FleetIconStyle.SYSTEM, colors.primary.toArgb())
                                }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = name,
                                    modifier = Modifier.size(48.dp).clickable { save(p to name, keepIcon = false) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (pack != null) pack = null else save(null, keepIcon = true) }) {
                Text(if (pack != null) "Back" else "Save", color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = {
                IconOverrideStore.set(settings, app.packageName, null)
                onDismiss()
            }) { Text("Reset", color = colors.muted) }
        },
    )
}
