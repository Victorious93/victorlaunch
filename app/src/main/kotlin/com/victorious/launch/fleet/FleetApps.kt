package com.victorious.launch.fleet

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.victorious.launch.core.fleet.FleetManifest
import com.victorious.launch.core.fleet.FleetManifestCodec
import com.victorious.launch.core.theme.FleetThemeConsumers
import com.victorious.launch.prefs.AppSettings

object FleetApps {
    @Suppress("DEPRECATION")
    fun installedMap(pm: PackageManager): Map<String, Pair<Int, String>> {
        val packages = pm.getInstalledPackages(0)
        return packages.associate { info ->
            val code =
                if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
            info.packageName to (code to (info.versionName ?: ""))
        }
    }

    /** Each installed fleet app's own label, so the Fleet page shows the name the app gives itself. */
    fun labels(pm: PackageManager): Map<String, String> =
        com.victorious.launch.core.fleet.KnownFleetApps.ALL.flatMap { it.packages }.mapNotNull { pkg ->
            try {
                pkg to pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }.toMap()

    /** Extra signer pins per package. Each pin only counts for the package it was added for. */
    fun extraPins(settings: AppSettings): Map<String, Set<String>> {
        val out = LinkedHashMap<String, MutableSet<String>>()
        fun addAll(source: Map<String, Collection<String>>) {
            source.forEach { (pkg, certs) -> out.getOrPut(pkg) { linkedSetOf() }.addAll(certs) }
        }
        addAll(FleetThemeConsumers.PINS)
        addAll(settings.sharePins())
        addAll(settings.themeExtraPins())
        return out
    }

    /**
     * The saved fleet feed (private apps left out), or, while no feed has been saved yet, the
     * bundled public catalog snapshot from fleet-manifest. See [com.victorious.launch.core.fleet.FleetCatalog].
     */
    fun loadManifest(settings: AppSettings): FleetManifest? {
        val raw = settings.lastFleetManifestJson()
        val saved =
            if (raw == null) {
                null
            } else {
                try {
                    FleetManifestCodec.parse(raw)
                } catch (_: Exception) {
                    null
                }
            }
        return com.victorious.launch.core.fleet.FleetCatalog.effective(saved)
    }

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode =
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Recently used packages, or null when usage access is not granted. */
    fun runningPackages(context: Context): Set<String>? {
        if (!hasUsageAccess(context)) return null
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return null
        val end = System.currentTimeMillis()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 60_000L, end) ?: return emptySet()
        return stats.map { it.packageName }.toSet()
    }
}
