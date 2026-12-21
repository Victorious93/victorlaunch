package com.victorious.launch.search

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.search.CustomShortcuts
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors

/** Your own named links in drawer search ("yt cats", "news"). Opens only on tap. */
@Composable
fun CustomShortcutRows(query: String, activity: Activity, settings: AppSettings?) {
    val list = remember(settings) { settings?.customShortcuts().orEmpty() }
    val hits = remember(query, list) { CustomShortcuts.search(list, query) }
    if (hits.isEmpty()) return
    val colors = LocalFleetColors.current
    Column {
        hits.forEach { h ->
            TextButton(onClick = {
                try {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(h.uri)).addCategory(Intent.CATEGORY_BROWSABLE))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(activity, "No app can open ${h.shortcut.name}", Toast.LENGTH_SHORT).show()
                } catch (_: SecurityException) {
                    Toast.makeText(activity, "No app can open ${h.shortcut.name}", Toast.LENGTH_SHORT).show()
                }
            }) {
                val label = if (h.extra.isEmpty()) h.shortcut.name else "${h.shortcut.name}: ${h.extra}"
                Text("↗ $label", color = colors.onBackground, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}
