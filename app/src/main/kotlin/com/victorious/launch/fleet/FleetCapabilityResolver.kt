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
        FleetCapabilities.status(feature, installedCerts(context.packageManager), AppSettings(context).themeExtraPins()) {
            offers(context, feature, it)
        }

    fun all(context: Context): List<FeatureStatus> =
        FleetCapabilities.all(installedCerts(context.packageManager), AppSettings(context).themeExtraPins()) { f, pkg ->
            offers(context, f, pkg)
        }

    /** An app's activity for the router-control contract, or null when it doesn't declare one. */
    fun routerControlIntent(context: Context, packageName: String): android.content.Intent? {
        val intent = android.content.Intent(FleetCapabilities.ROUTER_CONTROL_ACTION).setPackage(packageName)
        val hit = runCatching { context.packageManager.queryIntentActivities(intent, 0) }.getOrNull()?.firstOrNull() ?: return null
        val info = hit.activityInfo ?: return null
        if (!info.exported) return null
        return intent.setClassName(info.packageName, info.name)
    }

    /**
     * Whether an installed app really offers [feature]. Only router control asks: Mesh counts once
     * it declares the router-control contract, VictorMango when it has that or its router VPN switch.
     */
    private fun offers(context: Context, feature: FleetFeature, packageName: String): Boolean {
        if (feature != FleetFeature.ROUTER_CONTROL) return true
        if (routerControlIntent(context, packageName) != null) return true
        return packageName == com.victorious.launch.core.fleet.FleetVpnToggles.MANGO_PACKAGE &&
            com.victorious.launch.core.fleet.FleetVpnToggles.actionsFor(
                packageName,
                FleetToggleResolver.capability(context, packageName),
            ).isNotEmpty()
    }

    /** The package to hand [feature] to right now, or null to keep VictorLaunch's own. */
    fun handoffPackage(context: Context, feature: FleetFeature): String? =
        status(context, feature).takeIf { it.handedOff }?.packageName
}
