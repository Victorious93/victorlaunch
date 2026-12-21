package com.victorious.launch.search

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.search.SettingsCatalog
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors

/** System settings pages in drawer search ("wifi", "dnd", "dev"), Sesame style. Opens on tap only. */
@Composable
fun SettingsRows(query: String, activity: Activity, settings: AppSettings?) {
    if (settings?.isSearchSettingsEnabled() == false) return
    val pages =
        remember(query) {
            SettingsCatalog.search(query, Build.VERSION.SDK_INT) { action ->
                Intent(action).resolveActivity(activity.packageManager) != null
            }
        }
    if (pages.isEmpty()) return
    val colors = LocalFleetColors.current
    Column {
        pages.forEach { p ->
            TextButton(onClick = {
                try {
                    activity.startActivity(Intent(p.action))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(activity, "This phone has no ${p.title} screen", Toast.LENGTH_SHORT).show()
                } catch (_: SecurityException) {
                    Toast.makeText(activity, "This phone has no ${p.title} screen", Toast.LENGTH_SHORT).show()
                }
            }) {
                Text("Settings: ${p.title}", color = colors.onBackground, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}
