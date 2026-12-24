package com.victorious.launch.fleet

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.victorious.launch.core.fleet.FleetRepoLinks
import com.victorious.launch.theme.LocalFleetColors

/** Opens a fleet app's GitHub page in the browser. Returns false when there is no link or no browser. */
fun openFleetRepo(activity: Activity, repo: String?): Boolean {
    val url = FleetRepoLinks.url(repo) ?: return false
    return try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
        true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(activity, "No browser to open $url", Toast.LENGTH_SHORT).show()
        false
    }
}

/** The three-dot menu on a fleet app row. Shows nothing when the app has no GitHub link. */
@Composable
fun FleetRepoMenu(activity: Activity, name: String, repo: String?) {
    if (FleetRepoLinks.url(repo) == null) return
    val colors = LocalFleetColors.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.MoreVert, contentDescription = "More for $name", tint = colors.muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Open on GitHub", color = colors.onBackground) },
                onClick = {
                    open = false
                    openFleetRepo(activity, repo)
                },
            )
        }
    }
}
