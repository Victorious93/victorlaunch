package com.victorious.launch.addons

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.victorious.launch.core.addons.AddOn
import com.victorious.launch.core.addons.AddOnCatalog
import com.victorious.launch.core.addons.AddOnId
import com.victorious.launch.core.addons.AddOnReadiness
import com.victorious.launch.core.addons.AddOnWidget
import com.victorious.launch.core.fleet.FleetInstallPins
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.security.SigningCerts

/** Reads the Add-ons choices and the phone, and applies a switch. */
object AddOnRuntime {
    /** Where VictorLaunch's classes live, whatever the build's application id. */
    private const val CODE_PACKAGE = "com.victorious.launch"

    /** Fleet packages an add-on needs that are installed and signed with a pinned key. */
    fun trusted(context: Context, settings: AppSettings = AppSettings(context)): Set<String> {
        val pm = context.packageManager
        val extra = settings.themeExtraPins()
        return AddOnCatalog.ALL.flatMap { it.needsAnyOf }.toSet().filter { pkg ->
            val installed =
                try {
                    pm.getPackageInfo(pkg, 0)
                    true
                } catch (_: PackageManager.NameNotFoundException) {
                    false
                }
            installed &&
                SigningCerts.forPackage(pm, pkg).any { cert -> FleetInstallPins.isTrusted(pkg, cert, extra[pkg].orEmpty()) }
        }.toSet()
    }

    fun isOn(settings: AppSettings, id: AddOnId): Boolean =
        when (id) {
            AddOnId.NETWORK_MONITOR -> settings.isNetworkMonitorEnabled()
            AddOnId.SEARCH_EXTRAS -> settings.isSearchCalculatorEnabled() || settings.isSearchWebFallbackEnabled()
            else -> AddOnCatalog.isOn(id, settings.addOnChoices())
        }

    /** Switched on here; a caller that needs a fleet app still checks that app itself. */
    fun isOn(context: Context, id: AddOnId): Boolean = isOn(AppSettings(context), id)

    fun readiness(context: Context, addOn: AddOn, trusted: Set<String> = trusted(context)): AddOnReadiness =
        AddOnCatalog.readiness(addOn, trusted)

    /**
     * Saves the switch. For an add-on with its own widgets, switching it off also takes them out of
     * every widget list (and on puts them back); nothing is uninstalled and settings stay.
     */
    fun set(context: Context, id: AddOnId, on: Boolean) {
        val settings = AppSettings(context)
        when (id) {
            AddOnId.NETWORK_MONITOR, AddOnId.RECENTS, AddOnId.ROOT_MODULES -> return
            AddOnId.SEARCH_EXTRAS -> {
                settings.setSearchCalculatorEnabled(on)
                settings.setSearchWebFallbackEnabled(on)
            }
            else -> settings.setAddOn(id, on)
        }
        val state = if (on) PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        AddOnCatalog.get(id).providers.forEach { cls ->
            runCatching {
                context.packageManager.setComponentEnabledSetting(
                    ComponentName(context.packageName, CODE_PACKAGE + cls),
                    state,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
        if (id == AddOnId.ASSISTANT) runCatching { com.victorious.launch.widgets.DroidCommandWidgets.updateAll(context) }
    }

    /** The widget the add-on's Add widget button places, or null when it has none. */
    fun widgetComponent(context: Context, addOn: AddOn): ComponentName? =
        when (val w = addOn.widget) {
            is AddOnWidget.Own -> ComponentName(context.packageName, CODE_PACKAGE + w.providerClass)
            is AddOnWidget.FleetApp -> ComponentName(w.packageName, w.providerClass)
            null -> null
        }
}
