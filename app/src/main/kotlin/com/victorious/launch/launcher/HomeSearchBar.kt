package com.victorious.launch.launcher

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assistant
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.launcher.AppStore
import com.victorious.launch.core.launcher.AppStores
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.PackageIcon
import java.text.DateFormat
import java.util.Date

/** Finds installed app stores and opens one. Reads the package list only; nothing is sent. */
object StoreLauncher {
    @Suppress("DEPRECATION")
    fun discover(activity: Activity): List<AppStore> {
        val pm = activity.packageManager
        val found =
            buildList {
                val market = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MARKET)
                addAll(runCatching { pm.queryIntentActivities(market, 0) }.getOrDefault(emptyList()))
                val link = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${activity.packageName}"))
                addAll(runCatching { pm.queryIntentActivities(link, 0) }.getOrDefault(emptyList()))
            }.map { ri ->
                val pkg = ri.activityInfo.packageName
                AppStore(pkg, runCatching { ri.activityInfo.applicationInfo.loadLabel(pm).toString() }.getOrDefault(pkg))
            }
        val installed =
            AppStores.KNOWN.keys.filter { pkg ->
                try {
                    pm.getApplicationInfo(pkg, 0).enabled
                } catch (_: PackageManager.NameNotFoundException) {
                    false
                }
            }.toSet()
        return AppStores.merge(found, installed, activity.packageName)
    }

    fun open(activity: Activity, store: AppStore): Boolean {
        val launch = activity.packageManager.getLaunchIntentForPackage(store.packageName) ?: return false
        return try {
            activity.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: android.content.ActivityNotFoundException) {
            false
        }
    }
}

/**
 * The store button's behaviour: opens the remembered store, the only store, or a picker with
 * "Always use this store". Returns the composable dialog host plus a tap handler.
 */
@Composable
fun rememberStoreButton(activity: Activity, settings: AppSettings, onNote: (String) -> Unit): () -> Unit {
    var choices by remember { mutableStateOf<List<AppStore>?>(null) }
    val list = choices
    if (list != null) {
        var keep by remember { mutableStateOf(false) }
        val colors = LocalFleetColors.current
        AlertDialog(
            onDismissRequest = { choices = null },
            title = { Text("Open which app store?") },
            text = {
                Column {
                    list.forEach { store ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (keep) settings.setDefaultAppStore(store.packageName)
                                    choices = null
                                    if (!StoreLauncher.open(activity, store)) onNote("${store.label} has no screen to open")
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PackageIcon(store.packageName, store.label, size = 36.dp)
                            Text(store.label, color = colors.onBackground, fontSize = 15.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Checkbox(checked = keep, onCheckedChange = { keep = it })
                        Text("Always use this store", color = colors.muted, fontSize = 13.sp)
                    }
                    Text(
                        "Long-press the store button to choose again.",
                        color = colors.muted,
                        fontSize = 12.sp,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { choices = null }) { Text("Cancel") } },
        )
    }
    return {
        val stores = StoreLauncher.discover(activity)
        when (val c = AppStores.choose(stores, settings.defaultAppStore())) {
            is AppStores.Choice.Open -> if (!StoreLauncher.open(activity, c.store)) onNote("${c.store.label} has no screen to open")
            is AppStores.Choice.Ask -> choices = c.stores
            AppStores.Choice.None -> onNote("No app store is installed")
        }
    }
}

/** Opens the phone's assistant (Google Assistant, Gemini or whatever is set as the default). */
fun openAssistant(activity: Activity): Boolean =
    listOf(Intent(Intent.ACTION_VOICE_COMMAND), Intent(Intent.ACTION_ASSIST)).any { intent ->
        try {
            activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: android.content.ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

/** The pill above the dock: search, voice, assistant, store and today's date. */
@Composable
fun HomeSearchBar(
    activity: Activity,
    settings: AppSettings,
    onSearch: () -> Unit,
    onVoice: () -> Unit,
    onNote: (String) -> Unit,
) {
    val colors = LocalFleetColors.current
    val storeTap = rememberStoreButton(activity, settings, onNote)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(50),
        color = colors.tile.copy(alpha = 0.85f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 4.dp)) {
            Row(
                Modifier.weight(1f).clickable(onClickLabel = "Search apps") { onSearch() }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.muted, modifier = Modifier.size(20.dp))
                Text("Search", color = colors.muted, fontSize = 15.sp)
            }
            IconButton(onClick = onVoice) { Icon(Icons.Outlined.Mic, contentDescription = "Voice search", tint = colors.onBackground) }
            // DroidCommand owns the assistant when a pinned build is installed; otherwise the phone's own.
            var asking by remember { mutableStateOf(false) }
            IconButton(onClick = {
                if (droidCommandReady(activity)) {
                    asking = true
                } else if (!openAssistant(activity)) {
                    onNote("No assistant is set up on this phone")
                }
            }) {
                Icon(Icons.Outlined.Assistant, contentDescription = "Assistant", tint = colors.onBackground)
            }
            if (asking) AskDroidCommandDialog(activity, initial = "", onDismiss = { asking = false })
            StoreIconButton(onTap = storeTap, onLongPress = {
                settings.setDefaultAppStore(null)
                storeTap()
            })
            Text(
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date()).substringBeforeLast(','),
                color = colors.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(end = 10.dp),
            )
        }
    }
}

/** The store button: tap opens a store, long-press forgets the saved choice and asks again. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun StoreIconButton(onTap: () -> Unit, onLongPress: () -> Unit) {
    val colors = LocalFleetColors.current
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(48.dp)
            .combinedClickable(
                onClickLabel = "Open an app store",
                onLongClickLabel = "Choose the app store again",
                onClick = onTap,
                onLongClick = onLongPress,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Shop, contentDescription = "App store", tint = colors.onBackground)
    }
}
