package com.victorious.launch.setup

import android.app.Activity
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.audio.HeadsetButtonService
import com.victorious.launch.core.setup.SetupGuide
import com.victorious.launch.core.setup.SetupStep
import com.victorious.launch.fleet.FleetApps
import com.victorious.launch.island.IslandManager
import com.victorious.launch.launcher.LockScreenAccessibilityService
import com.victorious.launch.notify.NotificationBadgeStore
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.status.ControllerClient

/**
 * Reads the phone for each first-run setup step and opens the Android screen that fixes it.
 * Nothing here changes a setting by itself: every change is the user's tap in Android's own
 * screen, or a VictorLaunch switch that already exists in Settings.
 *
 * Victorious Framework
 */
object SetupChecks {
    /** Work profile owned by VictorLaunch, by another app, or none. */
    enum class WorkProfileOwner { NONE, VICTORLAUNCH, OTHER_APP }

    /** The guide opens by itself at most once per process, so a rotation or theme change doesn't bring it back. */
    @Volatile
    private var autoOpened = false

    /** True the first time it is called in this process when the guide should open by itself. */
    fun takeAutoOpen(context: Context, settings: AppSettings): Boolean {
        if (autoOpened) return false
        autoOpened = true
        return SetupGuide.shouldAutoOpen(guideState(context, settings))
    }

    /** Decides (once) and returns the stored guide state. */
    fun guideState(context: Context, settings: AppSettings): String {
        val stored = settings.setupStateRaw()
        val state = SetupGuide.resolve(stored, isFreshInstall(context), isDefaultHome(context))
        if (stored != state) settings.setSetupState(state)
        return state
    }

    /** [Likely] Android gives a new install the same first-install and last-update time. */
    fun isFreshInstall(context: Context): Boolean =
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.firstInstallTime == info.lastUpdateTime
        } catch (_: Exception) {
            false
        }

    fun isDefaultHome(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                return roles.isRoleHeld(RoleManager.ROLE_HOME)
            }
        }
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /** Android's "choose Home app" dialog where it exists, else null (use [homeSettingsIntent]). */
    fun homeRoleIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val roles = context.getSystemService(RoleManager::class.java) ?: return null
        if (!roles.isRoleAvailable(RoleManager.ROLE_HOME) || roles.isRoleHeld(RoleManager.ROLE_HOME)) return null
        return roles.createRequestRoleIntent(RoleManager.ROLE_HOME)
    }

    fun homeSettingsIntent(): Intent = Intent(Settings.ACTION_HOME_SETTINGS)

    fun notificationsReady(context: Context, settings: AppSettings): Boolean =
        settings.isNotificationBadgesEnabled() && NotificationBadgeStore.isListenerGranted(context)

    fun usageAccessGranted(context: Context): Boolean = FleetApps.hasUsageAccess(context)

    fun canInstallApps(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** A PIN, pattern, password or fingerprint exists, so Lock can ask for it. */
    fun hasScreenLock(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        ) == BiometricManager.BIOMETRIC_SUCCESS

    fun screenLockIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).putExtra(
                Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }

    fun controllerInstalled(context: Context, settings: AppSettings): Boolean =
        ControllerClient(context, settings).controllerInstalled()

    /** DroidCommand AI is installed and its signer matches the pin or the saved pairing. */
    fun controllerTrusted(context: Context, settings: AppSettings): Boolean {
        val client = ControllerClient(context, settings)
        return client.controllerInstalled() && client.controllerCertMatches()
    }

    fun workProfileSupported(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS)

    /**
     * [Likely] From the personal side Android doesn't say which app owns a work profile. If
     * VictorLaunch has a launchable copy in that profile, it is VictorLaunch's own Island (or an
     * older VictorLaunch's); otherwise another app made it.
     */
    fun workProfileOwner(context: Context, island: IslandManager): WorkProfileOwner {
        val user = island.workProfile() ?: return WorkProfileOwner.NONE
        val apps = context.getSystemService(LauncherApps::class.java)
        val mine =
            try {
                apps?.getActivityList(context.packageName, user)?.isNotEmpty() == true
            } catch (_: Exception) {
                false
            }
        return if (mine) WorkProfileOwner.VICTORLAUNCH else WorkProfileOwner.OTHER_APP
    }

    fun shizukuInstalled(context: Context): Boolean =
        com.victorious.launch.shizuku.ShizukuStarters.stockManagerIntent(context) != null

    fun shizukuReady(settings: AppSettings): Boolean =
        settings.isShizukuEnabled() && VictorLaunchApp.instance.shizuku.snapshot().ready

    fun accessibilityOn(context: Context): Boolean {
        if (LockScreenAccessibilityService.isEnabled() || HeadsetButtonService.enabled.value) return true
        val flat =
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return flat.split(':').any { ComponentName.unflattenFromString(it)?.packageName == context.packageName }
    }

    /** Steps this phone has already handled. */
    fun doneSteps(context: Context, settings: AppSettings, island: IslandManager): Set<SetupStep> =
        buildSet {
            if (isDefaultHome(context)) add(SetupStep.HOME)
            if (notificationsReady(context, settings)) add(SetupStep.NOTIFICATIONS)
            if (usageAccessGranted(context)) add(SetupStep.USAGE_ACCESS)
            if (canInstallApps(context)) add(SetupStep.INSTALL_APPS)
            if (hasScreenLock(context)) add(SetupStep.HIDE_AND_LOCK)
            if (controllerTrusted(context, settings)) add(SetupStep.DROIDCOMMAND)
            if (island.hasWorkProfile()) add(SetupStep.WORK_PROFILE)
            if (shizukuReady(settings)) add(SetupStep.SHIZUKU)
            if (accessibilityOn(context)) add(SetupStep.ACCESSIBILITY)
        }

    /** Steps this phone can't do. */
    fun unavailableSteps(context: Context, island: IslandManager): Set<SetupStep> =
        buildSet {
            if (!island.hasWorkProfile() && !workProfileSupported(context)) add(SetupStep.WORK_PROFILE)
        }

    /** Starts [intent]; if this phone has no such screen, tries [fallback], then Android Settings. */
    fun open(activity: Activity, intent: Intent, fallback: Intent? = null): Boolean {
        for (candidate in listOfNotNull(intent, fallback, Intent(Settings.ACTION_SETTINGS))) {
            try {
                activity.startActivity(candidate)
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    fun notificationAccessIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    fun usageAccessIntent(context: Context): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))

    fun usageAccessListIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun installAppsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    fun accessibilityIntent(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
}
