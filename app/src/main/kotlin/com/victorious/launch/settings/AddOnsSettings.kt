package com.victorious.launch.settings

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.addons.AddOnRuntime
import com.victorious.launch.core.addons.AddOn
import com.victorious.launch.core.addons.AddOnCatalog
import com.victorious.launch.core.addons.AddOnId
import com.victorious.launch.core.addons.AddOnReadiness
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.IconBadge
import com.victorious.launch.widgets.WidgetRequests

private fun AddOnId.icon(): ImageVector =
    when (this) {
        AddOnId.FLEET_STATUS -> Icons.Outlined.Hub
        AddOnId.ASSISTANT -> Icons.Outlined.AutoAwesome
        AddOnId.ROUTER_VPN -> Icons.Outlined.Router
        AddOnId.PYRA_CLAW -> Icons.Outlined.Sensors
        AddOnId.NETWORK_MONITOR -> Icons.Outlined.NetworkCheck
        AddOnId.SEARCH_EXTRAS -> Icons.Outlined.Search
        AddOnId.PC_INPUT -> Icons.Outlined.Keyboard
        AddOnId.DEVICE_STATS -> Icons.Outlined.Memory
        AddOnId.RECENTS -> Icons.Outlined.History
        AddOnId.ROOT_MODULES -> Icons.Outlined.Extension
    }

/**
 * Settings → Add-ons: one row per add-on with its switch, what it still needs, and buttons to
 * place its widget or open its own screen. [onOpen] opens an add-on's own screen, when it has one.
 */
@Composable
fun AddOnsList(
    activity: Activity,
    settings: AppSettings,
    onClose: () -> Unit,
    onOpen: (AddOnId) -> Unit,
    onFleet: () -> Unit,
) {
    val colors = LocalFleetColors.current
    var rev by remember { mutableIntStateOf(0) }
    val trusted = remember(rev) { AddOnRuntime.trusted(activity, settings) }
    Text(
        "Switch off what you don't use. Switching one off hides its buttons and tiles and takes its widgets out of the widget list; nothing is uninstalled and its settings stay. Only Root modules lists anything that needs root.",
        color = colors.muted,
        fontSize = 13.sp,
    )
    AddOnCatalog.ALL.forEachIndexed { i, addOn ->
        if (i > 0) HorizontalDivider(color = colors.muted.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
        AddOnRow(
            addOn = addOn,
            on = remember(rev) { AddOnRuntime.isOn(settings, addOn.id) },
            readiness = AddOnCatalog.readiness(addOn, trusted),
            onSwitch = { want ->
                AddOnRuntime.set(activity, addOn.id, want)
                rev++
            },
            onAddWidget = {
                AddOnRuntime.widgetComponent(activity, addOn)?.let {
                    // The home screen binds and places it (Android may ask once to allow it).
                    WidgetRequests.pending = it
                    onClose()
                }
            },
            onOpen = { onOpen(addOn.id) },
            onGetApp = onFleet,
        )
    }
}

@Composable
private fun AddOnRow(
    addOn: AddOn,
    on: Boolean,
    readiness: AddOnReadiness,
    onSwitch: (Boolean) -> Unit,
    onAddWidget: () -> Unit,
    onOpen: () -> Unit,
    onGetApp: () -> Unit,
) {
    val colors = LocalFleetColors.current
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(addOn.id.icon(), if (on) colors.primary else colors.muted)
            Column(Modifier.weight(1f)) {
                Text(addOn.title, color = colors.onBackground, fontSize = 16.sp)
                Text(addOn.summary, color = colors.muted, fontSize = 13.sp)
            }
            if (addOn.switchHere) Switch(checked = on, onCheckedChange = onSwitch)
        }
        val missing = readiness as? AddOnReadiness.NeedsApp
        if (missing != null) {
            Text("Needs ${missing.appName}, installed from the fleet.", color = colors.stale, fontSize = 12.sp, modifier = Modifier.padding(start = 54.dp, top = 4.dp))
        }
        Row(Modifier.padding(start = 46.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (missing != null) {
                TextButton(onClick = onGetApp) { Text("Get it", color = colors.primary) }
            } else if (addOn.widget != null && (on || !addOn.switchHere)) {
                OutlinedButton(onClick = onAddWidget) { Text("Add widget") }
            }
            if (!addOn.switchHere || addOn.id in OWN_SCREEN) {
                TextButton(onClick = onOpen) { Text(if (addOn.switchHere) "Settings" else "Open", color = colors.primary) }
            }
        }
    }
}

/** Add-ons whose settings live on a screen of their own. */
private val OWN_SCREEN = setOf(AddOnId.NETWORK_MONITOR, AddOnId.DEVICE_STATS, AddOnId.SEARCH_EXTRAS)
