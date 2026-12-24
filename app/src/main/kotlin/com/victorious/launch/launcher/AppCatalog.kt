package com.victorious.launch.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.UserHandle
import android.os.UserManager

data class LaunchableApp(
    val packageName: String,
    val label: String,
    val component: String,
    val user: UserHandle,
    val userSerial: Long,
    val isWorkProfile: Boolean,
    val category: com.victorious.launch.core.launcher.AppCategory = com.victorious.launch.core.launcher.AppCategory.OTHER,
    /** When the package was first installed on this phone, from LauncherActivityInfo; 0 if unknown. */
    val firstInstallMs: Long = 0L,
) {
    /** What a home or dock pin stores for this app (see [com.victorious.launch.core.launcher.PinIds]). */
    val pinId: String get() = com.victorious.launch.core.launcher.PinIds.of(packageName, isWorkProfile, userSerial)
}

class AppCatalog(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    fun allLaunchable(): List<LaunchableApp> {
        val mine = android.os.Process.myUserHandle()
        val mySerial = userManager.getSerialNumberForUser(mine)
        val sorting = CategorySorting.read(context.packageManager)
        return userManager.userProfiles.flatMap { user ->
            val serial = userManager.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user).map { info ->
                toLaunchable(info, serial, serial != mySerial, sorting)
            }
        }.sortedBy { it.label.lowercase() }
    }

    fun personal(): List<LaunchableApp> = allLaunchable().filterNot { it.isWorkProfile }

    fun island(): List<LaunchableApp> = allLaunchable().filter { it.isWorkProfile }

    fun loadIcon(app: LaunchableApp): Drawable? {
        val user = app.user
        val list = launcherApps.getActivityList(app.packageName, user)
        val info = list.firstOrNull { it.componentName.flattenToShortString() == app.component } ?: list.firstOrNull()
        return info?.getBadgedIcon(0)
    }

    /**
     * Opens [app] in its own profile. Failures, a paused work profile and a work-profile launch
     * that Android silently drops each end in a message or a prompt, never a dead tap
     * (see [ProfileLauncher]).
     */
    fun launch(app: LaunchableApp) {
        ProfileLauncher.open(context, launcherApps, userManager, app)
    }

    companion object {
        fun homeIntent(): Intent =
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

        /**
         * Settings → Dock & icons → App open animation, for app launches and app shortcuts alike;
         * null keeps the phone's own.
         */
        fun openOptions(context: Context): android.os.Bundle? {
            val anim =
                runCatching { com.victorious.launch.VictorLaunchApp.instance.settings.homeLayout().openAnimation }
                    .getOrDefault(com.victorious.launch.core.launcher.OpenAnimation.SYSTEM)
            val enter =
                when (anim) {
                    com.victorious.launch.core.launcher.OpenAnimation.SYSTEM -> return null
                    com.victorious.launch.core.launcher.OpenAnimation.ZOOM -> com.victorious.launch.R.anim.vl_open_zoom
                    com.victorious.launch.core.launcher.OpenAnimation.FADE -> com.victorious.launch.R.anim.vl_open_fade
                    com.victorious.launch.core.launcher.OpenAnimation.SLIDE_UP -> com.victorious.launch.R.anim.vl_open_slide_up
                    com.victorious.launch.core.launcher.OpenAnimation.NONE -> 0
                }
            val exit = if (enter == 0) 0 else com.victorious.launch.R.anim.vl_hold
            return android.app.ActivityOptions.makeCustomAnimation(context, enter, exit).toBundle()
        }
    }

    fun launchPackage(packageName: String): Boolean {
        val hit = personal().firstOrNull { it.packageName == packageName } ?: return false
        launch(hit)
        return true
    }

    private fun toLaunchable(info: LauncherActivityInfo, serial: Long, work: Boolean, sorting: CategorySorting): LaunchableApp =
        LaunchableApp(
            packageName = info.componentName.packageName,
            label = info.label.toString(),
            component = info.componentName.flattenToShortString(),
            user = info.user,
            userSerial = serial,
            isWorkProfile = work,
            firstInstallMs = info.firstInstallTime,
            category =
                sorting.overrides[info.componentName.packageName]
                    ?: com.victorious.launch.core.launcher.DrawerModel.categorize(
                        packageName = info.componentName.packageName,
                        androidCategory = info.applicationInfo.category,
                        isSystem = (info.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                        label = info.label.toString(),
                        fleetPackages = sorting.fleet,
                        marketPackages = sorting.markets,
                    ),
        )
}

/** What sorting needs once per app list: the user's picks, the fleet's packages and the app stores Android lists. */
internal class CategorySorting(
    val overrides: Map<String, com.victorious.launch.core.launcher.AppCategory>,
    val fleet: Set<String>,
    val markets: Set<String> = emptySet(),
) {
    companion object {
        fun read(pm: android.content.pm.PackageManager? = null): CategorySorting {
            val markets = pm?.let { marketPackages(it) }.orEmpty()
            return try {
                val settings = com.victorious.launch.VictorLaunchApp.instance.settings
                val feed = com.victorious.launch.fleet.FleetApps.loadManifest(settings)?.apps.orEmpty().map { it.applicationId }
                CategorySorting(settings.categoryOverrides(), com.victorious.launch.core.launcher.AppClassifier.fleetPackages(feed), markets)
            } catch (_: Exception) {
                // Settings not ready (tests, early start): automatic sorting with the built-in fleet list.
                CategorySorting(emptyMap(), com.victorious.launch.core.launcher.AppClassifier.FLEET_PACKAGES, markets)
            }
        }

        /** Apps that declare an app-market screen (CATEGORY_APP_MARKET). Reads the package list only. */
        private fun marketPackages(pm: android.content.pm.PackageManager): Set<String> =
            runCatching {
                val market = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_APP_MARKET)
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(market, 0).map { it.activityInfo.packageName }.toSet()
            }.getOrDefault(emptySet())
    }
}
