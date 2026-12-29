package com.victorious.launch.launcher

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.audio.HeadsetWatcher
import com.victorious.launch.island.IslandManager
import com.victorious.launch.lockdown.BiometricGate
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.status.ControllerClient
import com.victorious.launch.theme.FleetThemeResolver
import com.victorious.launch.theme.VictorLaunchTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class HomeActivity : FragmentActivity() {
    private lateinit var widgets: WidgetHostHolder

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = VictorLaunchApp.instance.settings
        // Count a previous start that never drew Home; repeated failures turn Safe Mode on.
        if (!VictorLaunchApp.homeDrawn) {
            val core = com.victorious.launch.core.launcher.SafeStartup
            settings.setSafeStartupState(core.onHomeStart(settings.safeStartupState(), System.currentTimeMillis()))
        }
        val catalog = AppCatalog(this)
        val island = IslandManager(this)
        val client = ControllerClient(this, settings)
        val gate = BiometricGate(this)
        val iconPack = IconPackManager(packageManager)
        // Parse the icon pack's appfilter.xml off the main thread before home first draws.
        lifecycleScope.launch(Dispatchers.IO) { iconPack.prewarm(settings.iconPackPackage()) }
        widgets = WidgetHostHolder(this)
        widgets.start()
        // Widget ids held back for an Undo that never ran (VictorLaunch stopped in those seconds).
        // Only on a fresh start: after a recreate, a widget picked just before may still be binding.
        if (savedInstanceState == null) widgets.releaseOrphans(settings)
        HeadsetWatcher.start(this)
        LauncherIntents.consume(intent)
        setContent {
            var themeTick by remember { mutableIntStateOf(0) }
            DisposableEffect(settings) {
                val listener =
                    SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                        if (key != null && key in AppSettings.THEME_KEYS) {
                            themeTick++
                        }
                    }
                settings.register(listener)
                onDispose { settings.unregister(listener) }
            }
            // Dark theme on a schedule: look twice a minute and redraw (and tell the fleet) when the window starts or ends.
            androidx.compose.runtime.LaunchedEffect(Unit) {
                var shown = FleetThemeResolver.current(this@HomeActivity, settings).mode
                while (true) {
                    kotlinx.coroutines.delay(30_000)
                    if (settings.themeSchedule().kind == com.victorious.launch.core.theme.ThemeSchedule.Kind.OFF) continue
                    val now = FleetThemeResolver.current(this@HomeActivity, settings).mode
                    if (now != shown) {
                        shown = now
                        themeTick++
                        com.victorious.launch.theme.FleetThemePublisher.publish(this@HomeActivity, settings)
                    }
                }
            }
            val snapshot = remember(themeTick) { FleetThemeResolver.current(this, settings) }
            VictorLaunchTheme(snapshot) {
                // Home drew: this start worked. Reset the failure count and keep the layouts as known-good.
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    androidx.compose.runtime.withFrameNanos { }
                    if (!VictorLaunchApp.homeDrawn) {
                        VictorLaunchApp.homeDrawn = true
                        val core = com.victorious.launch.core.launcher.SafeStartup
                        settings.setSafeStartupState(core.onHomeDrawn(settings.safeStartupState()))
                        settings.commitKnownGoodLayout()
                    }
                }
                HomeScreen(
                    settings = settings,
                    catalog = catalog,
                    island = island,
                    controller = client,
                    biometric = gate,
                    activity = this,
                    iconPack = iconPack,
                    widgets = widgets,
                )
            }
        }
    }

    /**
     * A D-pad or keyboard arrow can reach Compose while the focused item is being removed (a screen
     * closing, a list changing). Compose's focus search then throws
     * "ActiveParent must have a focusedChild" and the launcher crashes (seen in the emulator
     * monkey run on main, 2026-12-27). Drop that one key instead of crashing.
     */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        try {
            super.dispatchKeyEvent(event)
        } catch (e: IllegalStateException) {
            if (e.message?.contains("focusedChild") == true) {
                android.util.Log.w("VictorLaunch", "Ignored a focus-search crash on key " + event.keyCode)
                true
            } else {
                throw e
            }
        }

    override fun onNewIntent(intent: Intent) {
        // Read before super: once the new intent is handled, focus no longer tells the two cases apart.
        val arrival =
            com.victorious.launch.core.launcher.HomeButton.arrival(
                hadWindowFocus = hasWindowFocus(),
                broughtToFront = intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT != 0,
            )
        super.onNewIntent(intent)
        setIntent(intent)
        LauncherIntents.consume(intent)
        val isHome = intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)
        if (isHome) {
            when (arrival) {
                com.victorious.launch.core.launcher.HomeButton.Arrival.PRESS_WHILE_SHOWING -> LauncherIntents.homePresses.tryEmit(Unit)
                com.victorious.launch.core.launcher.HomeButton.Arrival.RETURN_FROM_APP ->
                    // A widget or shortcut that opens a screen (the "open" extra) decides what shows instead.
                    if (LauncherIntents.open.value.isNullOrBlank()) LauncherIntents.homeReturns.tryEmit(Unit)
            }
        }
    }

    // Restyles the status bar when Dock & icons changes it.
    private val lookListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key != null && key in AppSettings.LOOK_KEYS) applyStatusBar()
        }

    /** Home status bar: hidden (a swipe from the top brings it back for a moment) and icon colour. */
    private fun applyStatusBar() {
        val look = VictorLaunchApp.instance.settings.homeLayout()
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = look.darkStatusIcons
        if (look.hideStatusBar) {
            controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
    }

    override fun onStart() {
        super.onStart()
        VictorLaunchApp.instance.settings.register(lookListener)
    }

    override fun onStop() {
        VictorLaunchApp.instance.settings.unregister(lookListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        applyStatusBar()
        val appSettings = VictorLaunchApp.instance.settings
        // Settings per app: home is showing again, so put back what the last app changed.
        if (appSettings.perAppPending() != null) {
            lifecycleScope.launch(Dispatchers.IO) { com.victorious.launch.perapp.PerAppRunner.restore(this@HomeActivity, appSettings) }
        }
        // The PC keyboard & mouse widget follows whether Victorious Keyboard is installed.
        lifecycleScope.launch(Dispatchers.IO) { runCatching { com.victorious.launch.widgets.PcInputWidgets.updateAll(this@HomeActivity) } }
        lifecycleScope.launch(Dispatchers.IO) { runCatching { com.victorious.launch.widgets.DroidCommandWidgets.updateAll(this@HomeActivity) } }
        // Screen lock, Island and locked apps can change while away.
        lifecycleScope.launch(Dispatchers.IO) { runCatching { com.victorious.launch.widgets.SecurityWidgets.updateAll(this@HomeActivity) } }
        // One automatic launcher backup a day (Settings → Backup → Restore an automatic backup).
        lifecycleScope.launch(Dispatchers.IO) {
            com.victorious.launch.backup.AutoBackupStore.saveDailyIfDue(this@HomeActivity, appSettings)
        }
        // A remote layout.set may have been parked while a background activity start was blocked.
        if (com.victorious.launch.bridge.BridgeEvents.hasPending()) {
            com.victorious.launch.bridge.BridgeEvents.showPrompt(this)
        }
    }

    override fun onDestroy() {
        HeadsetWatcher.stop()
        if (this::widgets.isInitialized) {
            widgets.stop()
        }
        super.onDestroy()
    }
}
