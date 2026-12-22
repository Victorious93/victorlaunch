package com.victorious.launch.search

import android.app.Activity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.search.ShortcutEntry
import com.victorious.launch.core.search.ShortcutSearch
import com.victorious.launch.launcher.AppActions
import com.victorious.launch.launcher.AppShortcut
import com.victorious.launch.launcher.LaunchableApp
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * App shortcuts in drawer search (Sesame style). Shortcuts are read once each time the drawer
 * opens, only from apps that are visible in the drawer, and kept in memory while it is open.
 * A tap opens the shortcut through Android's LauncherApps, the same way the long-press menu does.
 */
@Composable
fun ShortcutRows(query: String, activity: Activity, apps: List<LaunchableApp>, settings: AppSettings?) {
    val enabled = settings?.isSearchShortcutsEnabled() ?: true
    if (!enabled) return
    var loaded by remember { mutableStateOf<List<Pair<LaunchableApp, AppShortcut>>>(emptyList()) }
    LaunchedEffect(apps) {
        // Locked apps (Settings > Lockdown) only open after biometrics; their shortcuts stay out
        // of search so they can't be opened around the prompt.
        val locked = settings?.launcherPreferences()?.lockedPackages?.toSet().orEmpty()
        loaded = withContext(Dispatchers.IO) { AppActions.allShortcuts(activity, apps.filterNot { it.packageName in locked }) }
    }
    val entries =
        remember(loaded) {
            loaded.map { (app, s) ->
                ShortcutEntry(
                    key = "${app.userSerial}/${app.packageName}/${s.info.id}",
                    packageName = app.packageName,
                    appLabel = app.label,
                    label = s.label,
                    longLabel = s.info.longLabel?.toString().orEmpty(),
                )
            }
        }
    val byKey = remember(loaded) { loaded.associateBy { (app, s) -> "${app.userSerial}/${app.packageName}/${s.info.id}" } }
    // Shortcuts you open often rise among equal matches, like apps (rank by what you open).
    val booster = remember(entries) { settings?.usageBooster() ?: { _: String -> 0 } }
    val hits = remember(entries, query, booster) { ShortcutSearch.rank(entries, query, boost = { key -> booster("shortcut:$key") }) }
    if (hits.isEmpty()) return
    val colors = LocalFleetColors.current
    Column {
        hits.forEach { e ->
            TextButton(onClick = {
                byKey[e.key]?.let { (_, s) ->
                    settings?.recordUse("shortcut:${e.key}")
                    AppActions.startShortcut(activity, s)
                }
            }) {
                Text("${e.appLabel}: ${e.label}", color = colors.onBackground, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}
