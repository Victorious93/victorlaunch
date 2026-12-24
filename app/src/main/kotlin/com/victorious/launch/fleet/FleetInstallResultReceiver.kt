package com.victorious.launch.fleet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import com.victorious.launch.core.fleet.FleetInstallRoute
import com.victorious.launch.core.fleet.FleetUpdateFailure
import com.victorious.launch.core.fleet.FleetUpdateState

/**
 * Android's answer to a fleet install session started by [FleetUpdateWorker]. Not exported: only
 * the PendingIntent VictorLaunch handed to PackageInstaller reaches it.
 */
class FleetInstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appId = intent.getStringExtra(FleetUpdates.KEY_APP) ?: return
        val appName = intent.getStringExtra(FleetUpdates.KEY_NAME).orEmpty().ifBlank { appId }
        val route =
            intent.getStringExtra(FleetUpdates.KEY_ROUTE)
                ?.let { runCatching { FleetInstallRoute.valueOf(it) }.getOrNull() }
                ?: FleetInstallRoute.SESSION_PROMPT
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm =
                    if (Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                if (confirm == null) {
                    FleetUpdates.failed(context, appId, appName, FleetUpdateState.Failed(FleetUpdateFailure.INSTALL, "Android asked to confirm but sent no confirm screen"))
                } else {
                    FleetUpdates.needsConfirm(context, appId, appName, confirm)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> FleetUpdates.finished(context, appId, appName, route)
            else -> {
                val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                val message =
                    when (status) {
                        PackageInstaller.STATUS_FAILURE_ABORTED -> "The install was cancelled"
                        PackageInstaller.STATUS_FAILURE_BLOCKED -> "Android blocked the install"
                        PackageInstaller.STATUS_FAILURE_CONFLICT -> "It conflicts with the copy on the phone (different signer?)"
                        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This phone can't run that build"
                        PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage"
                        PackageInstaller.STATUS_FAILURE_INVALID -> "Android says the APK is invalid"
                        else -> "Android refused the install"
                    } + (detail?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
                FleetUpdates.failed(context, appId, appName, FleetUpdateState.Failed(FleetUpdateFailure.INSTALL, message))
            }
        }
    }
}
