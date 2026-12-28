package com.victorious.launch.settings

import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import com.victorious.launch.launcher.toComposeShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors
import com.victorious.launch.ui.pageInsets

/** Dock, icon and grid customization. Changes apply when you close this screen. */
@Composable
fun DockIconSettingsScreen(
    settings: AppSettings,
    onClose: () -> Unit,
    onThemeGallery: () -> Unit = {},
) {
    val colors = LocalFleetColors.current
    var cfg by remember { mutableStateOf(settings.homeLayout()) }
    var homeCols by remember { mutableIntStateOf(settings.launcherPreferences().gridColumns.coerceIn(3, 6)) }

    fun save(next: HomeLayoutConfig) {
        cfg = next.clamped()
        settings.setHomeLayout(cfg)
    }

    @Composable
    fun Stepper(label: String, value: Int, range: IntRange, step: Int = 1, suffix: String = "", onChange: (Int) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
            Text(label, color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { onChange((value - step).coerceIn(range)) }, enabled = value > range.first) {
                Text("−", color = colors.primary, fontSize = 18.sp)
            }
            Text("$value$suffix", color = colors.primary, fontSize = 14.sp)
            TextButton(onClick = { onChange((value + step).coerceIn(range)) }, enabled = value < range.last) {
                Text("+", color = colors.primary, fontSize = 18.sp)
            }
        }
    }

    @Composable
    fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
            Text(label, color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Switch(checked = value, onCheckedChange = onChange)
        }
    }

    @Composable
    fun Header(text: String) {
        Text(text, color = colors.secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
    }

    Column(Modifier.fillMaxSize().pageInsets().padding(16.dp).verticalScroll(rememberScrollState())) {
        SettingsPageHeader("Dock & icons", "Dock size, icon size and labels", Icons.Outlined.Apps, colors.primary, onBack = onClose)

        TextButton(onClick = onThemeGallery) { Text("Theme gallery (palettes & icon packs)…", color = colors.primary) }
        Header("Home")
        Toggle("Lock home layout (no adding, removing or moving)", cfg.layoutLocked) { save(cfg.copy(layoutLocked = it)) }
        var autoAdd by remember { mutableStateOf(settings.isAutoAddNewApps()) }
        Toggle("Add new apps to home", autoAdd) {
            settings.setAutoAddNewApps(it, System.currentTimeMillis())
            autoAdd = it
        }
        Header("Dock")
        Toggle("Search bar above the dock (search, voice, assistant, app store, date)", cfg.homeSearchBar) { save(cfg.copy(homeSearchBar = it)) }
        Stepper("Apps per dock screen", cfg.dockIcons, HomeLayoutConfig.DOCK_ICONS) { save(cfg.copy(dockIcons = it)) }
        Stepper("Dock pages (swipes)", cfg.dockPages, HomeLayoutConfig.DOCK_PAGES) { save(cfg.copy(dockPages = it)) }
        Stepper("Rows per dock page", cfg.dockRows, HomeLayoutConfig.DOCK_ROWS) { save(cfg.copy(dockRows = it)) }
        Toggle("Swipe-up dock (hidden behind a handle)", cfg.dockSwipeUp) { save(cfg.copy(dockSwipeUp = it)) }
        Toggle("Dock background", cfg.dockBackground) { save(cfg.copy(dockBackground = it)) }
        if (cfg.dockBackground) {
            Stepper("Corner radius", cfg.dockRadiusDp, HomeLayoutConfig.DOCK_RADIUS, step = 4, suffix = "dp") { save(cfg.copy(dockRadiusDp = it)) }
            Stepper("Background opacity", cfg.dockOpacityPct, HomeLayoutConfig.DOCK_OPACITY, step = 10, suffix = "%") { save(cfg.copy(dockOpacityPct = it)) }
        }
        Toggle("Labels under dock icons", cfg.dockLabels) { save(cfg.copy(dockLabels = it)) }
        Stepper("Dock widget height", cfg.dockWidgetDp, HomeLayoutConfig.DOCK_WIDGET_DP, step = 8, suffix = "dp") { save(cfg.copy(dockWidgetDp = it)) }
        Text(
            "Long-press an empty part of the dock to add, replace or remove a dock widget.",
            color = colors.muted,
            fontSize = 12.sp,
        )
        val swipeLabel = when (cfg.dockPages) {
            1 -> "1 page (no swipe)"
            2 -> "2 pages (1 swipe)"
            else -> "${cfg.dockPages} pages (${cfg.dockPages - 1} swipes)"
        }
        Text(
            "Dock holds ${cfg.dockCapacity} apps (${cfg.dockPageCapacity} per screen × $swipeLabel). Pinning past that drops the oldest.",
            color = colors.muted,
            fontSize = 12.sp,
        )

        Header("Icons")
        Stepper("Icon size", cfg.iconScalePct, HomeLayoutConfig.ICON_SCALE, step = 10, suffix = "%") { save(cfg.copy(iconScalePct = it)) }
        Text("Icon shape", color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
            com.victorious.launch.core.launcher.IconShape.entries.forEach { shape ->
                val picked = cfg.iconShape == shape
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(end = 10.dp).clickable { save(cfg.copy(iconShape = shape)) }.padding(4.dp),
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(shape.toComposeShape())
                            .background(if (picked) colors.primary else colors.muted.copy(alpha = 0.5f)),
                    )
                    Text(shape.title, color = if (picked) colors.primary else colors.muted, fontSize = 11.sp)
                }
            }
        }
        Toggle("Show labels", cfg.showLabels) { save(cfg.copy(showLabels = it)) }
        if (cfg.showLabels) {
            Stepper("Label size", cfg.labelSizeSp, HomeLayoutConfig.LABEL_SP, suffix = "sp") { save(cfg.copy(labelSizeSp = it)) }
        }

        Header("Home grid")
        Stepper("Columns", homeCols, 3..6) {
            homeCols = it
            settings.setGridColumns(it)
        }
        Stepper("Rows", cfg.homeRows, HomeLayoutConfig.HOME_ROWS) { save(cfg.copy(homeRows = it)) }
        Text("Page scroll effect", color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.victorious.launch.core.launcher.ScrollEffect.entries.forEach { e ->
                val picked = cfg.scrollEffect == e
                TextButton(onClick = { save(cfg.copy(scrollEffect = e)) }) {
                    Text(e.title, color = if (picked) colors.primary else colors.muted, fontSize = if (picked) 15.sp else 14.sp)
                }
            }
        }
        Toggle("Infinite scroll: past the last page comes the first", cfg.infiniteScroll) { save(cfg.copy(infiniteScroll = it)) }
        Toggle("Hide the status bar on home (swipe down from the top to see it)", cfg.hideStatusBar) { save(cfg.copy(hideStatusBar = it)) }
        Toggle("Dark status bar icons (for light wallpapers)", cfg.darkStatusIcons) { save(cfg.copy(darkStatusIcons = it)) }
        Toggle("Wallpaper moves with the pages", cfg.wallpaperScroll) { save(cfg.copy(wallpaperScroll = it)) }

        Header("Trackpad page")
        var trackpadOn by remember { mutableStateOf(settings.isTrackpadPageEnabled()) }
        Toggle("Trackpad page after the last home page (mouse and keyboard for your PC)", trackpadOn) {
            trackpadOn = it
            settings.setTrackpadPageEnabled(it)
        }
        if (trackpadOn) {
            var sens by remember { mutableIntStateOf(settings.trackpadSensitivityPct()) }
            var accel by remember { mutableIntStateOf(settings.trackpadAccelerationPct()) }
            Stepper("Pointer speed", sens, com.victorious.launch.core.trackpad.MoveBatcher.SENSITIVITY, step = 25, suffix = "%") {
                sens = it
                settings.setTrackpadSensitivityPct(it)
            }
            Stepper("Acceleration", accel, com.victorious.launch.core.trackpad.MoveBatcher.ACCELERATION, step = 10, suffix = "%") {
                accel = it
                settings.setTrackpadAccelerationPct(it)
            }
            Text(
                "Swipe past the last home page to reach the trackpad. It moves the mouse on a PC through Victorious Keyboard.",
                color = colors.muted,
                fontSize = 12.sp,
            )
        }
        Text("Folder preview", color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
            com.victorious.launch.core.launcher.FolderStyle.entries.forEach { st ->
                val picked = cfg.folderStyle == st
                TextButton(onClick = { save(cfg.copy(folderStyle = st)) }) {
                    Text(st.title, color = if (picked) colors.primary else colors.muted, fontSize = if (picked) 15.sp else 14.sp)
                }
            }
        }
        Text("Folder background", color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
            com.victorious.launch.core.launcher.FolderShape.entries.forEach { sh ->
                val picked = cfg.folderShape == sh
                TextButton(onClick = { save(cfg.copy(folderShape = sh)) }) {
                    Text(sh.title, color = if (picked) colors.primary else colors.muted, fontSize = if (picked) 15.sp else 14.sp)
                }
            }
        }
        Text("App open animation", color = colors.onBackground, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
            com.victorious.launch.core.launcher.OpenAnimation.entries.forEach { a ->
                val picked = cfg.openAnimation == a
                TextButton(onClick = { save(cfg.copy(openAnimation = a)) }) {
                    Text(a.title, color = if (picked) colors.primary else colors.muted, fontSize = if (picked) 15.sp else 14.sp)
                }
            }
        }

        Header("App drawer grid")
        Stepper("Columns", cfg.drawerColumns, HomeLayoutConfig.DRAWER_COLUMNS) { save(cfg.copy(drawerColumns = it)) }
        Toggle("Most used apps row at the top (uses Settings > Search > Rank by use)", cfg.drawerMostUsed) { save(cfg.copy(drawerMostUsed = it)) }
        Stepper("Rows per screen", cfg.drawerRows, HomeLayoutConfig.DRAWER_ROWS) { save(cfg.copy(drawerRows = it)) }
        Toggle("A to Z scroll bar", cfg.drawerFastScroll) { save(cfg.copy(drawerFastScroll = it)) }
        Toggle("Remember drawer position", cfg.drawerRememberPosition) { save(cfg.copy(drawerRememberPosition = it)) }
        Toggle("Close drawer after opening an app", cfg.drawerCloseAfterLaunch) { save(cfg.copy(drawerCloseAfterLaunch = it)) }

        TextButton(onClick = {
            save(HomeLayoutConfig())
            homeCols = 4
            settings.setGridColumns(4)
        }, modifier = Modifier.padding(top = 12.dp)) {
            Text("Reset to defaults", color = colors.muted)
        }
    }
}
