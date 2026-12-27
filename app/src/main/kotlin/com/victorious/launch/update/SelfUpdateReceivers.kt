package com.victorious.launch.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/**
 * Android's answer to the self-update install session. Not exported: only the PendingIntent
 * VictorLaunch gave PackageInstaller reaches it. When Android wants the user to confirm, the
 * confirm screen is opened from here.
 */
class SelfUpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm =
                if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
            if (confirm != null) {
                runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            } else {
                SelfUpdate.onInstallStatus(context, PackageInstaller.STATUS_FAILURE, "no confirm screen")
            }
            return
        }
        SelfUpdate.onInstallStatus(context, status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
    }

    companion object {
        const val ACTION = "com.victorious.launch.action.SELF_UPDATE_INSTALL"
    }
}

/**
 * After VictorLaunch updates itself, Android stops the launcher. When VictorLaunch is the Home
 * app, Android starts it again for Home; this receiver also asks for Home so the user lands back
 * on the home screen rather than on whatever was in front. MY_PACKAGE_REPLACED is sent only to
 * the updated app itself.
 */
class SelfUpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        java.io.File(context.cacheDir, "victorlaunch-update.apk").delete()
        val home =
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .setPackage(context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (home.resolveActivity(context.packageManager) != null) {
            runCatching { context.startActivity(home) }
        }
    }
}
