package com.victorious.launch.settings

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.settings.SettingsCatalog
import com.victorious.launch.core.settings.SettingsPage
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.GlassCard
import com.victorious.launch.ui.GroupLabel
import com.victorious.launch.ui.SettingRow

/** Which page of Settings is open and what is typed in its search box. */
data class SettingsView(val page: SettingsPage?, val query: String)

val LocalSettingsView = staticCompositionLocalOf { SettingsView(null, "") }

/** Remembers the open page while a sub-screen (gestures, theme gallery) is shown, so Back returns to it. */
object SettingsNav {
    var lastPage: SettingsPage? = null
}

fun isDefaultHome(activity: Activity): Boolean =
    try {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        activity.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == activity.packageName
    } catch (_: RuntimeException) {
        false
    }

private fun SettingsPage.icon(): ImageVector =
    when (this) {
        SettingsPage.LOOK -> Icons.Outlined.Palette
        SettingsPage.HOME -> Icons.Outlined.Home
        SettingsPage.SEARCH -> Icons.Outlined.Search
        SettingsPage.FLEET -> Icons.Outlined.Hub
        SettingsPage.ACCOUNTS -> Icons.Outlined.AccountCircle
        SettingsPage.ADDONS -> Icons.Outlined.Extension
        SettingsPage.PRIVACY -> Icons.Outlined.Shield
        SettingsPage.POWER -> Icons.Outlined.Bolt
        SettingsPage.SYSTEM -> Icons.Outlined.SettingsBackupRestore
        SettingsPage.HELP -> Icons.AutoMirrored.Outlined.HelpOutline
    }

@Composable
private fun SettingsPage.tint(): Color {
    val colors = LocalFleetColors.current
    return when (group) {
        "Personalize" -> colors.primary
        "Fleet & accounts" -> colors.secondary
        "Safety & power" -> colors.stale
        else -> colors.muted
    }
}

@Composable
fun SettingsHubHeader(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val colors = LocalFleetColors.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text("Settings", color = colors.onBackground, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("VictorLaunch · Victorious Framework", color = colors.muted, fontSize = 13.sp)
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Outlined.Close, contentDescription = "Close settings", tint = colors.onBackground)
        }
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        placeholder = { Text("Search settings", color = colors.muted) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.muted) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Clear search", tint = colors.muted)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors =
            TextFieldDefaults.colors(
                focusedTextColor = colors.onBackground,
                unfocusedTextColor = colors.onBackground,
                focusedContainerColor = colors.surface.copy(alpha = 0.92f),
                unfocusedContainerColor = colors.surface.copy(alpha = 0.92f),
                focusedIndicatorColor = colors.primary.copy(alpha = 0.6f),
                unfocusedIndicatorColor = colors.primary.copy(alpha = 0.18f),
                cursorColor = colors.primary,
            ),
    )
}

@Composable
fun SettingsHub(
    isDefaultHome: Boolean,
    onMakeDefault: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
) {
    val colors = LocalFleetColors.current
    if (!isDefaultHome) {
        GlassCard(modifier = Modifier.padding(top = 16.dp), accent = colors.stale) {
            Text("VictorLaunch isn't your Home app yet", color = colors.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(
                "Make it the default so the Home button, gestures and widgets open here.",
                color = colors.muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
            Button(onClick = onMakeDefault, modifier = Modifier.padding(top = 10.dp)) { Text("Make default") }
        }
    }
    SettingsCatalog.groups().forEach { (group, pages) ->
        GroupLabel(group)
        GlassCard(padding = 8.dp) {
            pages.forEach { page ->
                SettingRow(
                    title = page.title,
                    summary = page.summary,
                    icon = page.icon(),
                    tint = page.tint(),
                    onClick = { onOpen(page) },
                )
            }
        }
    }
}

/**
 * Header for a page opened from Settings, in the main list's style: back, the page's icon tile in
 * its group colour, a large title and the page's one-line summary.
 */
@Composable
fun SettingsPageHeader(page: SettingsPage, onBack: () -> Unit) =
    SettingsPageHeader(page.title, page.summary, page.icon(), page.tint(), onBack)

/** The same header for screens opened from a Settings page, such as Home gestures or Dock & icons. */
@Composable
fun SettingsPageHeader(title: String, summary: String?, icon: ImageVector, tint: Color, onBack: () -> Unit) {
    val colors = LocalFleetColors.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = colors.onBackground)
        }
        com.victorious.launch.ui.IconBadge(icon, tint, size = 44.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, color = colors.onBackground, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            if (!summary.isNullOrBlank()) Text(summary, color = colors.muted, fontSize = 13.sp, maxLines = 2)
        }
    }
}
