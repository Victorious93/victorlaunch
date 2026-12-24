package com.victorious.launch.fleet

import android.content.Context
import android.content.pm.PackageManager
import com.victorious.launch.core.fleet.FeatureStatus
import com.victorious.launch.core.fleet.FleetCapabilities
import com.victorious.launch.core.fleet.FleetFeature
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.security.SigningCerts

/** Reads installed fleet apps and their certs, then asks [FleetCapabilities] who owns what. */
object FleetCapabilityResolver {
    private fun installedCerts(pm: PackageManager): Map<String, List<String>> =
        FleetCapabilities.ALL_PACKAGES.mapNotNull { pkg ->
            val installed =
                try {
                    pm.getPackageInfo(pkg, 0)
                    true
                } catch (_: PackageManager.NameNotFoundException) {
                    false
                }
            if (installed) pkg to SigningCerts.forPackage(pm, pkg) else null
        }.toMap()

    fun status(context: Context, feature: FleetFeature): FeatureStatus =
        FleetCapabilities.status(feature, installedCerts(context.packageManager), AppSettings(context).themeExtraPins())

    fun all(context: Context): List<FeatureStatus> =
        FleetCapabilities.all(installedCerts(context.packageManager), AppSettings(context).themeExtraPins())

    /** The package to hand [feature] to right now, or null to keep VictorLaunch's own. */
    fun handoffPackage(context: Context, feature: FleetFeature): String? =
        status(context, feature).takeIf { it.handedOff }?.packageName
}
