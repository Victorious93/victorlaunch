package com.victorious.launch.launcher

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast

object GestureActions {
    /** Uses the hidden StatusBarManager API (EXPAND_STATUS_BAR is a normal permission). */
    fun expandNotifications(context: Context): Boolean =
        try {
            @Suppress("WrongConstant")
            val sbm = context.getSystemService("statusbar") ?: return false
            sbm.javaClass.getMethod("expandNotificationsPanel").invoke(sbm)
            true
        } catch (e: Exception) {
            Toast.makeText(context, "Could not expand notifications on this device", Toast.LENGTH_SHORT).show()
            false
        }

    /** Opens quick settings through the same StatusBarManager API (EXPAND_STATUS_BAR is already held). */
    fun expandQuickSettings(context: Context): Boolean =
        try {
            @Suppress("WrongConstant")
            val sbm = context.getSystemService("statusbar") ?: return false
            sbm.javaClass.getMethod("expandSettingsPanel").invoke(sbm)
            true
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open quick settings on this device", Toast.LENGTH_SHORT).show()
            false
        }

    fun openRecents(context: Context) {
        if (LockScreenAccessibilityService.recents()) return
        Toast.makeText(
            context,
            "Turn on \"VictorLaunch gesture actions\" in Accessibility to open Recent apps with a gesture",
            Toast.LENGTH_LONG,
        ).show()
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun lockScreen(context: Context) {
        if (LockScreenAccessibilityService.lock()) return
        Toast.makeText(
            context,
            "Turn on \"VictorLaunch gesture actions\" in Accessibility to lock with a gesture",
            Toast.LENGTH_LONG,
        ).show()
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Opens a fleet app's own screen through its public launch intent; VictorLaunch runs nothing itself. */
    fun openFleetShortcut(context: Context, shortcut: com.victorious.launch.core.launcher.FleetShortcut) {
        val pm = context.packageManager
        val intent =
            if (shortcut.intentAction == null) {
                pm.getLaunchIntentForPackage(shortcut.packageName)
            } else {
                Intent(shortcut.intentAction).setPackage(shortcut.packageName).addCategory(Intent.CATEGORY_DEFAULT)
                    .takeIf { it.resolveActivity(pm) != null }
            }
        if (intent == null) {
            val installed = runCatching { pm.getPackageInfo(shortcut.packageName, 0) }.isSuccess
            val note =
                if (installed) {
                    "This version of ${shortcut.appName} has no ${shortcut.title} shortcut. Update ${shortcut.appName} to use it."
                } else {
                    "${shortcut.appName} isn't installed on this phone."
                }
            Toast.makeText(context, note, Toast.LENGTH_LONG).show()
            return
        }
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "${shortcut.appName} couldn't open ${shortcut.title}", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, "${shortcut.appName} couldn't open ${shortcut.title}", Toast.LENGTH_SHORT).show()
        }
    }

    /** Opens a shortcut that [packageName] publishes, as a gesture's "Open an app shortcut". */
    fun startShortcut(context: Context, packageName: String, shortcutId: String) {
        try {
            com.victorious.launch.perapp.PerAppRunner.beforeLaunch(context, com.victorious.launch.VictorLaunchApp.instance.settings, packageName)
            context.getSystemService(android.content.pm.LauncherApps::class.java)
                .startShortcut(packageName, shortcutId, null, AppCatalog.openOptions(context), android.os.Process.myUserHandle())
        } catch (e: Exception) {
            // Removed, disabled, or VictorLaunch isn't the default home (needed to start shortcuts).
            Toast.makeText(context, "That shortcut isn't available any more", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchPackage(context: Context, catalog: AppCatalog, packageName: String) {
        if (catalog.launchPackage(packageName)) return
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            com.victorious.launch.perapp.PerAppRunner.beforeLaunch(context, com.victorious.launch.VictorLaunchApp.instance.settings, packageName)
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), AppCatalog.openOptions(context))
        } else {
            Toast.makeText(context, "$packageName is not installed", Toast.LENGTH_SHORT).show()
        }
    }
}
