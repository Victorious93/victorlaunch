package com.victorious.launch.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HomeGesture
import com.victorious.launch.audio.HeadsetButtonService
import com.victorious.launch.launcher.LaunchableApp
import androidx.compose.runtime.collectAsState
import java.text.DateFormat
import java.util.Date
import com.victorious.launch.launcher.LockScreenAccessibilityService
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors

/** Nova-style gesture assignment. */
@Composable
fun GestureSettingsScreen(
    settings: AppSettings,
    apps: List<LaunchableApp>,
    activity: android.app.Activity,
    onClose: () -> Unit,
) {
    val colors = LocalFleetColors.current
    var bindings by remember { mutableStateOf(settings.gestureBindings()) }
    var editing by remember { mutableStateOf<HomeGesture?>(null) }
    var pickingApp by remember { mutableStateOf(false) }
    var pickingPage by remember { mutableStateOf(false) }
    var pickingShortcut by remember { mutableStateOf(false) }
    var shortcutApp by remember { mutableStateOf<com.victorious.launch.launcher.LaunchableApp?>(null) }

    fun save(g: HomeGesture, b: GestureBinding) {
        settings.setGestureBinding(g, b)
        bindings = settings.gestureBindings()
        editing = null
        pickingApp = false
        pickingPage = false
        pickingShortcut = false
        shortcutApp = null
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Home gestures", color = colors.primary, fontSize = 22.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Close", color = colors.primary) }
        }
        Text(
            "Swipe left/right always turns pages. Lock screen and Recent apps need the optional \"VictorLaunch gesture actions\" accessibility service (" +
                (if (LockScreenAccessibilityService.isEnabled()) "on" else "off") + ").",
            color = colors.muted,
            fontSize = 12.sp,
        )
        TextButton(
            onClick = {
                activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
        ) { Text("Open Accessibility settings", color = colors.secondary) }

        val gesture = editing
        if (gesture == null) {
            val rowFor: @Composable (HomeGesture) -> Unit = { g ->
                val b = GestureMap.resolve(g, bindings)
                val label =
                    when (b.action) {
                        GestureAction.LAUNCH_APP -> "Launch " + (apps.firstOrNull { it.packageName == b.packageName }?.label ?: b.packageName)
                        GestureAction.JUMP_TO_PAGE -> "Jump to " + pageName(GestureMap.pageOf(b) ?: 1)
                        GestureAction.APP_SHORTCUT -> {
                            val pkg = GestureMap.shortcutOf(b)?.first
                            "Shortcut in " + (apps.firstOrNull { it.packageName == pkg }?.label ?: pkg)
                        }
                        else -> b.action.label
                    }
                TextButton(onClick = { editing = g }) {
                    Text("${g.label}: $label", color = colors.primary)
                }
            }
            GestureMap.ASSIGNABLE.forEach { rowFor(it) }
            Text(
                "Home button: pressing Home while on home closes an open panel, then goes back to the main page. " +
                    "Pressing it again on the main page runs the action you pick here.",
                color = colors.muted,
                fontSize = 12.sp,
            )
            Text("Headset", color = colors.secondary, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp))
            Text(
                "Connect and disconnect run when a wired, USB or Bluetooth headset connects or disconnects. Notifications and Lock screen " +
                    "work from any app; Launch app, Open app drawer and Open search run only when the home screen is " +
                    "in front, because Android blocks launchers from opening apps in the background.",
                color = colors.muted,
                fontSize = 12.sp,
            )
            GestureMap.HEADSET_TRIGGERS.forEach { rowFor(it) }
            val buttonsOn by HeadsetButtonService.enabled.collectAsState()
            val lastSeen by HeadsetButtonService.lastSeenMs.collectAsState()
            Text(
                "Button presses need the optional \"VictorLaunch headset buttons\" accessibility service (" +
                    (if (buttonsOn) "on" else "off") + "). Wired and USB headsets only; Bluetooth buttons go " +
                    "straight to your music app. Presses are not taken away from the music app, so a double press " +
                    "may also skip a track. Last button press seen: " +
                    (if (lastSeen == 0L) "none yet" else DateFormat.getTimeInstance().format(Date(lastSeen))) + ".",
                color = colors.muted,
                fontSize = 12.sp,
            )
            TextButton(
                onClick = { activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            ) { Text("Open Accessibility settings", color = colors.secondary) }
        } else if (pickingShortcut) {
            val app = shortcutApp
            if (app == null) {
                Text("Which app's shortcut for ${gesture.label}?", color = colors.secondary, modifier = Modifier.padding(top = 12.dp))
                TextButton(onClick = { pickingShortcut = false }) { Text("Back", color = colors.muted) }
                apps.filterNot { it.isWorkProfile }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }.forEach { a ->
                    TextButton(onClick = { shortcutApp = a }) { Text(a.label, color = colors.primary) }
                }
            } else {
                Text("Shortcuts of ${app.label}", color = colors.secondary, modifier = Modifier.padding(top = 12.dp))
                TextButton(onClick = { shortcutApp = null }) { Text("Back", color = colors.muted) }
                val shortcuts = remember(app) { com.victorious.launch.launcher.AppActions.shortcuts(activity, app) }
                if (shortcuts.isEmpty()) {
                    Text(
                        "${app.label} offers no shortcuts, or VictorLaunch isn't your default home app (Android only shows shortcuts to it then).",
                        color = colors.muted,
                        fontSize = 12.sp,
                    )
                }
                shortcuts.forEach { sc ->
                    TextButton(onClick = {
                        save(gesture, GestureBinding(GestureAction.APP_SHORTCUT, GestureMap.shortcutTarget(app.packageName, sc.info.id)))
                    }) { Text(sc.label, color = colors.primary) }
                }
            }
        } else if (pickingPage) {
            Text("Which page for ${gesture.label}?", color = colors.secondary, modifier = Modifier.padding(top = 12.dp))
            TextButton(onClick = { pickingPage = false }) { Text("Back", color = colors.muted) }
            (0..GestureMap.MAX_JUMP_PAGE).forEach { page ->
                TextButton(onClick = { save(gesture, GestureBinding(GestureAction.JUMP_TO_PAGE, page.toString())) }) {
                    Text(pageName(page), color = colors.primary)
                }
            }
            Text(
                "A page that doesn't exist yet goes to your last page.",
                color = colors.muted,
                fontSize = 12.sp,
            )
        } else if (!pickingApp) {
            Text("${gesture.label} →", color = colors.secondary, modifier = Modifier.padding(top = 12.dp))
            val current = GestureMap.resolve(gesture, bindings).action
            GestureMap.actionsFor(gesture).forEach { a ->
                TextButton(
                    onClick = {
                        when (a) {
                            GestureAction.LAUNCH_APP -> pickingApp = true
                            GestureAction.JUMP_TO_PAGE -> pickingPage = true
                            GestureAction.APP_SHORTCUT -> pickingShortcut = true
                            else -> save(gesture, GestureBinding(a))
                        }
                    },
                ) {
                    Text(if (a == current) "● ${a.label}" else "○ ${a.label}", color = if (a == current) colors.primary else colors.muted)
                }
            }
            TextButton(onClick = { editing = null }) { Text("Back", color = colors.muted) }
        } else {
            Text("Pick an app for ${gesture.label}", color = colors.secondary, modifier = Modifier.padding(top = 12.dp))
            TextButton(onClick = { pickingApp = false }) { Text("Back", color = colors.muted) }
            apps.sortedBy { it.label.lowercase() }.forEach { app ->
                TextButton(onClick = { save(gesture, GestureBinding(GestureAction.LAUNCH_APP, app.packageName)) }) {
                    Text(app.label, color = colors.primary)
                }
            }
        }
    }
}

/** Pager page 0 is the Fleet dashboard; home pages count from 1, as on the page dots. */
private fun pageName(page: Int): String = if (page == 0) "Fleet dashboard" else "Home page $page"
