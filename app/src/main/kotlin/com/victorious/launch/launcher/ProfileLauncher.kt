package com.victorious.launch.launcher

import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.util.Log
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.launcher.WorkLaunch
import com.victorious.launch.island.IslandManager
import com.victorious.launch.island.userIdOf
import com.victorious.launch.perapp.PerAppRunner

/**
 * Opens an app in its own profile and makes sure a tap never ends in nothing.
 *
 * Work-profile (Island) apps go through [LauncherApps.startMainActivity] with the app's own
 * UserHandle. Android can drop that launch without an error, so for work apps VictorLaunch checks
 * a moment later whether anything opened and, if not, says so and offers App info or (when the
 * user has turned Shizuku on) an "Open with Shizuku" button. A paused work profile gets a
 * "Turn on work apps" prompt instead of a silent tap. Every outcome is logged under [TAG], so
 * Dev panel → Export logcat shows what Android did.
 */
internal object ProfileLauncher {
    const val TAG = "VictorLaunch/Launch"

    fun open(
        context: Context,
        launcherApps: LauncherApps,
        userManager: UserManager,
        app: LaunchableApp,
        afterTurnOn: Boolean = false,
    ) {
        val cn = ComponentName.unflattenFromString(app.component)
        if (cn == null) {
            Log.w(TAG, "bad component ${app.component}")
            toast(context, WorkLaunch.failureMessage(app.label, app.isWorkProfile, null))
            return
        }
        val profileExists = runCatching { userManager.userProfiles.contains(app.user) }.getOrDefault(true)
        val quiet =
            app.isWorkProfile && profileExists &&
                runCatching { userManager.isQuietModeEnabled(app.user) }.getOrDefault(false)
        when (WorkLaunch.before(app.isWorkProfile, profileExists, quiet)) {
            WorkLaunch.Before.PROFILE_GONE -> {
                Log.w(TAG, "profile gone for ${app.component}")
                toast(context, "The work profile for ${app.label} isn't on this phone any more.")
            }
            WorkLaunch.Before.ASK_TURN_ON ->
                if (afterTurnOn) {
                    toast(context, "Work apps are still turning on. Tap ${app.label} again in a moment.")
                } else {
                    askTurnOn(context, launcherApps, userManager, app)
                }
            WorkLaunch.Before.OPEN -> start(context, launcherApps, cn, app)
        }
    }

    private fun start(context: Context, launcherApps: LauncherApps, cn: ComponentName, app: LaunchableApp) {
        // Settings per app: change this app's settings first; home puts them back.
        PerAppRunner.beforeLaunch(context, VictorLaunchApp.instance.settings, app.packageName)
        val options = AppCatalog.openOptions(context)
        val first = tryStart(launcherApps, cn, app, options)
        if (first == null) {
            watch(context, launcherApps, cn, app, canRetryPlain = options != null)
            return
        }
        Log.w(TAG, "start failed with options for ${app.component} (work=${app.isWorkProfile}), retrying plain", first)
        // The open animation's options are the one extra this launcher adds; try once without them.
        val second = tryStart(launcherApps, cn, app, null)
        if (second == null) {
            watch(context, launcherApps, cn, app, canRetryPlain = false)
            return
        }
        Log.w(TAG, "start failed for ${app.component} (work=${app.isWorkProfile})", second)
        if (app.isWorkProfile && second is IllegalStateException) {
            // Android says the profile is disabled: the same answer as a paused profile.
            askTurnOn(context, launcherApps, context.getSystemService(UserManager::class.java), app)
            return
        }
        toast(context, WorkLaunch.failureMessage(app.label, app.isWorkProfile, second))
    }

    /** Null when Android took the launch; otherwise what it threw. */
    private fun tryStart(launcherApps: LauncherApps, cn: ComponentName, app: LaunchableApp, options: Bundle?): Throwable? =
        try {
            launcherApps.startMainActivity(cn, app.user, null, options)
            null
        } catch (e: Exception) {
            e
        }

    /**
     * For a work app, look again after [WorkLaunch.IGNORED_AFTER_MS]: if home is still in front
     * with focus, Android dropped the launch. Try once more without the open animation (the one
     * extra this launcher sends), then say so instead of leaving the tap unanswered.
     */
    private fun watch(
        context: Context,
        launcherApps: LauncherApps,
        cn: ComponentName,
        app: LaunchableApp,
        canRetryPlain: Boolean,
    ) {
        Log.i(TAG, "started ${app.component} (work=${app.isWorkProfile}, plain=${!canRetryPlain})")
        if (!app.isWorkProfile) return
        val activity = context as? FragmentActivity ?: return
        Handler(Looper.getMainLooper()).postDelayed({
            if (activity.isFinishing || activity.isDestroyed) return@postDelayed
            val resumed = activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!WorkLaunch.looksIgnored(resumed, activity.hasWindowFocus())) return@postDelayed
            Log.w(TAG, "launch of ${app.component} in user ${userIdOf(app.user)} looks ignored by Android")
            if (canRetryPlain && tryStart(launcherApps, cn, app, null) == null) {
                watch(activity, launcherApps, cn, app, canRetryPlain = false)
            } else {
                showIgnored(activity, app)
            }
        }, WorkLaunch.IGNORED_AFTER_MS)
    }

    private fun showIgnored(activity: FragmentActivity, app: LaunchableApp) {
        val privileged = runCatching { VictorLaunchApp.instance.privileged }.getOrNull()
        val shizukuReady = privileged?.isReady() == true
        val cause = ignoredCause(activity, app)
        Log.w(TAG, "launch of ${app.component} ignored, cause=$cause")
        val builder =
            AlertDialog.Builder(activity)
                .setTitle("${app.label} didn't open")
                .setMessage(WorkLaunch.ignoredMessage(app.label, cause, shizukuReady))
                .setNegativeButton("Close", null)
        when (cause) {
            WorkLaunch.IgnoredCause.NOT_DEFAULT_HOME ->
                builder.setNeutralButton("Default apps") { _, _ ->
                    runCatching {
                        activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                    }.onFailure { runCatching { activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) } }
                }
            WorkLaunch.IgnoredCause.APP_GONE -> Unit
            else -> builder.setNeutralButton("App info") { _, _ -> AppActions.appInfo(activity, app) }
        }
        if (shizukuReady && cause != WorkLaunch.IgnoredCause.APP_GONE && cause != WorkLaunch.IgnoredCause.FROZEN) {
            builder.setPositiveButton("Open with Shizuku") { _, _ -> openWithShizuku(activity, app) }
        }
        runCatching { builder.show() }
    }

    /** Reads what the phone can say about why a work launch was dropped. Each read may fail: null. */
    private fun ignoredCause(context: Context, app: LaunchableApp): WorkLaunch.IgnoredCause {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        val userManager = context.getSystemService(UserManager::class.java)
        val cn = ComponentName.unflattenFromString(app.component)
        val appEnabled =
            runCatching {
                launcherApps.isPackageEnabled(app.packageName, app.user) &&
                    (cn == null || launcherApps.isActivityEnabled(cn, app.user))
            }.getOrNull()
        val suspended =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val info = launcherApps.getApplicationInfo(app.packageName, 0, app.user)
                    info != null && (info.flags and android.content.pm.ApplicationInfo.FLAG_SUSPENDED) != 0
                }.getOrNull()
            } else {
                null
            }
        val unlocked = runCatching { userManager.isUserUnlocked(app.user) }.getOrNull()
        val isHome = runCatching { isDefaultHome(context) }.getOrNull()
        return WorkLaunch.ignoredCause(isHome, unlocked, suspended, appEnabled)
    }

    private fun isDefaultHome(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roles = context.getSystemService(android.app.role.RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                return roles.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
            }
        }
        val home = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /** Runs `am start --user N -n component` through Shizuku, off the main thread. Only after a tap. */
    private fun openWithShizuku(context: Context, app: LaunchableApp) {
        val argv = WorkLaunch.amStartArgv(app.component, userIdOf(app.user))
        if (argv == null) {
            toast(context, WorkLaunch.failureMessage(app.label, app.isWorkProfile, null))
            return
        }
        val main = Handler(Looper.getMainLooper())
        Thread({
            val result =
                runCatching { VictorLaunchApp.instance.privileged.exec(argv) }
                    .getOrElse { com.victorious.launch.shizuku.PrivilegedResult(false, it.message ?: "Shizuku error") }
            val failed = !result.ok || WorkLaunch.amStartFailed(result.detail)
            Log.i(TAG, "shizuku am start ${app.component}: ok=${!failed} ${result.detail.take(300)}")
            if (failed) {
                main.post { toast(context, "Shizuku couldn't open ${app.label}: ${result.detail.take(120)}") }
            }
        }, "vl-work-launch").start()
    }

    private fun askTurnOn(context: Context, launcherApps: LauncherApps, userManager: UserManager, app: LaunchableApp) {
        val activity = context as? FragmentActivity
        if (activity == null) {
            toast(context, "Work apps are paused. Turn them on to open ${app.label}.")
            return
        }
        runCatching {
            AlertDialog.Builder(activity)
                .setTitle("Work apps are paused")
                .setMessage("Turn on work apps to open ${app.label}.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Turn on") { _, _ -> turnOn(activity, launcherApps, userManager, app) }
                .show()
        }
    }

    private fun turnOn(activity: FragmentActivity, launcherApps: LauncherApps, userManager: UserManager, app: LaunchableApp) {
        val done =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                // A default launcher may do this; Android may ask for the work PIN first.
                runCatching { userManager.requestQuietModeEnabled(false, app.user) }
                    .onFailure { Log.w(TAG, "requestQuietModeEnabled refused", it) }
                    .getOrNull()
            } else {
                null
            }
        if (done == true) {
            Handler(Looper.getMainLooper()).postDelayed({
                open(activity, launcherApps, userManager, app, afterTurnOn = true)
            }, TURN_ON_SETTLE_MS)
            return
        }
        if (done == false) {
            // Android is showing its own unlock or confirm screen; the user taps the app again after.
            return
        }
        // Not allowed (VictorLaunch isn't the default home app, or Android older than 9): try the
        // Island screen's own Resume, which uses Shizuku when it is on.
        if (runCatching { IslandManager(activity).resumeWorkProfile() }.getOrDefault(false)) {
            Handler(Looper.getMainLooper()).postDelayed({
                open(activity, launcherApps, userManager, app, afterTurnOn = true)
            }, TURN_ON_SETTLE_MS)
        } else {
            toast(activity, "Couldn't turn on work apps. Use the Work apps tile in Quick Settings.")
        }
    }

    private const val TURN_ON_SETTLE_MS = 900L

    private fun toast(context: Context, msg: String) {
        runCatching { Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
    }
}
