package com.victorious.launch.mods

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.victorious.launch.core.launcher.AppCategory
import com.victorious.launch.core.launcher.AppClassifier
import java.util.zip.ZipFile

/** What the compatibility lists need, read once from the phone's installed apps. */
data class XposedScan(
    val modules: List<ModuleFacts>,
    val apps: List<AppFacts>,
    val systemPackages: Set<String>,
    val installed: Set<String>,
)

/**
 * Finds Xposed modules and checks which apps LSPatch could patch. Reads only the manifests and
 * APK entry names of installed apps; nothing leaves the phone. Run it off the main thread.
 */
object XposedScanner {
    private val INTEGRITY_WORDS = listOf("bank", "pay", "wallet", "cash", "venmo", "paypal", "credit")

    @Suppress("DEPRECATION")
    fun scan(pm: PackageManager, ownPackage: String): XposedScan {
        val all = installedWithMeta(pm)
        val system = all.filter { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 }.map { it.packageName }.toSet()
        val modules = mutableListOf<ModuleFacts>()
        val apps = mutableListOf<AppFacts>()
        for (info in all) {
            try {
                scanOne(pm, info, ownPackage, system, modules, apps)
            } catch (_: Exception) {
                // One unreadable app must not stop the whole check.
            }
        }
        return XposedScan(
            modules = modules.sortedBy { it.label.lowercase() },
            apps = apps.sortedBy { it.label.lowercase() },
            systemPackages = system,
            installed = all.map { it.packageName }.toSet(),
        )
    }

    /**
     * Asking for every app's metadata in one call can overflow the binder buffer on a phone
     * with many apps (TransactionTooLargeException), which left the card stuck on
     * "Checking modules". On failure, list apps without metadata, then read each one alone.
     */
    @Suppress("DEPRECATION")
    private fun installedWithMeta(pm: PackageManager): List<ApplicationInfo> =
        try {
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
        } catch (_: Exception) {
            pm.getInstalledApplications(0).map { bare ->
                runCatching { pm.getApplicationInfo(bare.packageName, PackageManager.GET_META_DATA) }.getOrDefault(bare)
            }
        }

    private fun scanOne(
        pm: PackageManager,
        info: ApplicationInfo,
        ownPackage: String,
        system: Set<String>,
        modules: MutableList<ModuleFacts>,
        apps: MutableList<AppFacts>,
    ) {
        val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(info.packageName)
        val entries = apkEntries(info.sourceDir)
        val meta = info.metaData
        val classic = meta?.containsKey("xposedmodule") == true || "assets/xposed_init" in entries
        val modern = "META-INF/xposed/java_init.list" in entries
        if (classic || modern) {
            modules +=
                ModuleFacts(
                    packageName = info.packageName,
                    label = label,
                    minApi = XposedCompat.parseMinApi(meta?.get("xposedminversion")),
                    scope = scopeOf(pm, info, modern),
                    modernApi = modern,
                    description = meta?.get("xposeddescription")?.toString(),
                )
        }
        val launchable = pm.getLaunchIntentForPackage(info.packageName) != null
        if (!launchable || info.packageName == ownPackage) return
        val isSystem = info.packageName in system
        val category = AppClassifier.categorize(info.packageName, label, info.category, isSystem)
        apps +=
            AppFacts(
                packageName = info.packageName,
                label = label,
                isSystem = isSystem,
                isPatched = entries.any { it.startsWith("assets/lspatch/") } || (android.os.Build.VERSION.SDK_INT >= 28 && info.appComponentFactory?.contains("lspatch", ignoreCase = true) == true),
                integritySensitive = category == AppCategory.FINANCE || INTEGRITY_WORDS.any { label.lowercase().contains(it) },
            )
    }

    /** Names of the few entries we look for; an unreadable APK gives none. */
    private fun apkEntries(path: String?): Set<String> {
        if (path.isNullOrBlank()) return emptySet()
        return try {
            ZipFile(path).use { zip ->
                val wanted = mutableSetOf<String>()
                for (e in zip.entries()) {
                    val n = e.name
                    if (n == "assets/xposed_init" || n.startsWith("META-INF/xposed/") || n.startsWith("assets/lspatch/")) wanted += n
                }
                wanted
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun scopeOf(pm: PackageManager, info: ApplicationInfo, modern: Boolean): List<String> {
        if (modern) {
            val text =
                try {
                    ZipFile(info.sourceDir).use { zip ->
                        zip.getEntry("META-INF/xposed/scope.list")?.let { e -> zip.getInputStream(e).bufferedReader().use { it.readText() } }
                    }
                } catch (_: Exception) {
                    null
                }
            if (text != null) return XposedCompat.parseScope(text)
        }
        val res = info.metaData?.getInt("xposedscope", 0) ?: 0
        if (res == 0) return emptyList()
        return try {
            pm.getResourcesForApplication(info).getStringArray(res).toList().flatMap { XposedCompat.parseScope(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
