package com.victorious.launch.mods

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import com.victorious.launch.security.SigningCerts
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Read-only PackageManager check for VictorRoot. Never requests root or runs shell commands.
 */
object VictorRootInspector {
    @Suppress("DEPRECATION")
    fun inspect(
        pm: PackageManager,
        extraPins: Map<String, List<String>> = emptyMap(),
        minVersionCode: Long = ModificationCenter.MIN_VICTORROOT_VERSION_CODE,
    ): VictorRootCheck {
        val info =
            try {
                pm.getPackageInfo(ModificationCenter.VICTORROOT_PACKAGE, 0)
            } catch (_: Exception) {
                return ModificationCenter.checkVictorRoot(
                    installed = false,
                    certs = emptyList(),
                    versionCode = null,
                    minVersionCode = minVersionCode,
                )
            }
        val versionCode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                info.versionCode.toLong()
            }
        val certs = SigningCerts.forPackage(pm, ModificationCenter.VICTORROOT_PACKAGE)
        return ModificationCenter.checkVictorRoot(
            installed = true,
            certs = certs,
            versionCode = versionCode,
            versionName = info.versionName,
            extraPins = extraPins[ModificationCenter.VICTORROOT_PACKAGE].orEmpty(),
            minVersionCode = minVersionCode,
        )
    }

    /**
     * Explicit user-triggered read-only refresh of installed framework managers.
     * Never requests root and never runs during launcher startup.
     */
    fun refreshInstalledEvidence(
        pm: PackageManager,
        store: ModificationCenterStore,
        nowMs: Long,
        bootCount: Int?,
    ): FrameworkStatusView {
        val installedTools =
            ModsIntents.installedPackages(
                pm,
                ModsTool.LSPOSED.stockPackages + ModsTool.LSPATCH.stockPackages,
            )
        val installedRoots = ModsIntents.installedPackages(pm, RootManagers.PACKAGES.keys)
        val rootKind = RootManagers.installedKind(installedRoots)
        val hasVector = ModsTool.LSPOSED.stockPackages.any { it in installedTools }
        val hasLspatch = ModsTool.LSPATCH.stockPackages.any { it in installedTools }
        val frameworkName =
            when {
                hasVector && hasLspatch -> "Vector-V & LSPatch-V managers"
                hasVector -> "Vector-V manager"
                hasLspatch -> "LSPatch-V manager"
                else -> null
            }
        if (frameworkName == null) {
            store.clear()
        } else {
            store.recordVerified(
                frameworkName = frameworkName,
                rootProvider = rootKind?.title,
                nowMs = nowMs,
                bootCount = bootCount,
            )
        }
        return ModificationCenter.evaluateFrameworkStatus(store.readSnapshot(), nowMs, bootCount)
    }
}

/**
 * Stores the last verified Modification Center framework snapshot in non-secret preferences.
 * Read-only on open; never triggers root.
 */
class ModificationCenterStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readSnapshot(): FrameworkSnapshot? {
        if (!prefs.contains(KEY_VERIFIED_AT) && !prefs.getBoolean(KEY_DENIED, false)) return null
        val denied = prefs.getBoolean(KEY_DENIED, false)
        val ts = if (prefs.contains(KEY_VERIFIED_AT)) prefs.getLong(KEY_VERIFIED_AT, 0L) else null
        val boot = if (prefs.contains(KEY_BOOT_COUNT)) prefs.getInt(KEY_BOOT_COUNT, -1).takeIf { it >= 0 } else null
        return FrameworkSnapshot(
            frameworkName = prefs.getString(KEY_FRAMEWORK, null),
            rootProvider = prefs.getString(KEY_ROOT_PROVIDER, null),
            verifiedAtMs = ts,
            bootCount = boot,
            denied = denied,
        )
    }

    fun recordVerified(
        frameworkName: String,
        rootProvider: String?,
        nowMs: Long,
        bootCount: Int?,
    ) {
        val edit =
            prefs.edit()
                .putString(KEY_FRAMEWORK, frameworkName)
                .putLong(KEY_VERIFIED_AT, nowMs)
                .putBoolean(KEY_DENIED, false)
        if (rootProvider != null) edit.putString(KEY_ROOT_PROVIDER, rootProvider) else edit.remove(KEY_ROOT_PROVIDER)
        if (bootCount != null) edit.putInt(KEY_BOOT_COUNT, bootCount) else edit.remove(KEY_BOOT_COUNT)
        edit.apply()
    }

    fun recordDenied(nowMs: Long, bootCount: Int?) {
        val edit =
            prefs.edit()
                .remove(KEY_FRAMEWORK)
                .remove(KEY_ROOT_PROVIDER)
                .putLong(KEY_VERIFIED_AT, nowMs)
                .putBoolean(KEY_DENIED, true)
        if (bootCount != null) edit.putInt(KEY_BOOT_COUNT, bootCount) else edit.remove(KEY_BOOT_COUNT)
        edit.apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "victorlaunch_mod_center"
        private const val KEY_FRAMEWORK = "framework_name"
        private const val KEY_ROOT_PROVIDER = "root_provider"
        private const val KEY_VERIFIED_AT = "verified_at_ms"
        private const val KEY_BOOT_COUNT = "boot_count"
        private const val KEY_DENIED = "denied"

        fun currentBootCount(context: Context): Int? =
            runCatching {
                Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
            }.getOrNull()

        fun formatTimestamp(epochMs: Long): String =
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(epochMs))
    }
}
