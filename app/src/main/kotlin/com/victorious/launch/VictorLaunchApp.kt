package com.victorious.launch

import android.app.Application
import com.victorious.launch.battery.BatteryAlerts
import com.victorious.launch.core.bridge.ActionAuditLog
import com.victorious.launch.network.NetworkMonitorController
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.shizuku.PrivilegedOps
import com.victorious.launch.share.FleetSharePublisher
import com.victorious.launch.theme.FleetThemePublisher
import com.victorious.launch.shizuku.ShizukuSession
import com.victorious.launch.github.GitHubRefresh

class VictorLaunchApp : Application() {
    lateinit var settings: AppSettings
        private set
    lateinit var shizuku: ShizukuSession
        private set
    lateinit var privileged: PrivilegedOps
        private set
    lateinit var network: NetworkMonitorController
        private set
    val actionAudit = ActionAuditLog()

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = AppSettings(this)
        trackSafeStartup()
        settings.nodeId()
        shizuku =
            ShizukuSession(
                userEnabled = { settings.isShizukuEnabled() },
                onChanged = { privileged.refreshBinding() },
            )
        privileged = PrivilegedOps(this, settings, shizuku)
        network = NetworkMonitorController(this, settings, privileged, shizuku)
        shizuku.start()
        if (settings.isShizukuEnabled()) {
            privileged.refreshBinding()
        }
        if (settings.isNetworkMonitorEnabled()) {
            network.start()
        }
        FleetSharePublisher.publish(this, settings)
        FleetThemePublisher.publish(this, settings)
        GitHubRefresh.schedule(this)
        com.victorious.launch.island.wipe.InactivityWipeController.start(this)
        if (settings.isBatteryAlertEnabled()) {
            BatteryAlerts.sync(this)
        }
    }

    /**
     * Safe startup: a crash anywhere before Home has drawn counts as a failed start. The handler
     * records it (and clears the pending flag so the next start doesn't count it twice), then lets
     * the system handle the crash as usual. Process deaths that skip the handler are counted by
     * the pending flag on the next Home start instead.
     */
    private fun trackSafeStartup() {
        homeDrawn = false
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            if (!homeDrawn) {
                runCatching {
                    val core = com.victorious.launch.core.launcher.SafeStartup
                    settings.setSafeStartupState(core.onCrashDuringStart(settings.safeStartupState(), System.currentTimeMillis()))
                }
            }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        /** True once Home has drawn cleanly in this process. */
        @Volatile
        var homeDrawn: Boolean = false

        lateinit var instance: VictorLaunchApp
            private set
    }
}
