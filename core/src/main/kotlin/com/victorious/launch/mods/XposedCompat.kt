package com.victorious.launch.mods

/**
 * Compatibility of Xposed modules and apps with LSPosed (root) and LSPatch (no root).
 *
 * Facts used, from the module's own manifest and APK: `xposedminversion` (the Xposed API it
 * needs), `xposedscope` or `META-INF/xposed/scope.list` (the apps it hooks). LSPatch embeds a
 * module into one app it re-signs, so it cannot reach system apps or the Android framework;
 * those modules need LSPosed. [Likely] LSPosed serves Xposed API up to 93 and the modern API 100.
 */
data class ModuleFacts(
    val packageName: String,
    val label: String,
    val minApi: Int?,
    val scope: List<String>,
    /** The module ships the modern API entry (`META-INF/xposed/java_init.list`). */
    val modernApi: Boolean = false,
    val description: String? = null,
)

enum class ModuleFit(val label: String) {
    BOTH("Works with LSPosed and LSPatch"),
    LSPOSED_ONLY("LSPosed only: hooks system apps"),
    NEEDS_NEWER("Needs a newer LSPosed"),
}

data class AppFacts(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    /** LSPatch has already patched this app (its loader or config is in the APK). */
    val isPatched: Boolean,
    /** Banking, payment or wallet apps: they often check Play Integrity and refuse re-signed copies. */
    val integritySensitive: Boolean,
)

enum class PatchFit(val label: String) {
    PATCHABLE("Can be patched"),
    PATCHED("Already patched"),
    INTEGRITY_RISK("May refuse to run when patched"),
    SYSTEM_APP("System app: use LSPosed"),
}

object XposedCompat {
    /** Highest classic Xposed API LSPosed serves. */
    const val LSPOSED_MAX_CLASSIC_API = 93

    /** Scope entries that are the framework, not an app. */
    private val FRAMEWORK = setOf("android", "system", "system_server")

    fun moduleFit(module: ModuleFacts, systemPackages: Set<String>): ModuleFit {
        val min = module.minApi
        if (!module.modernApi && min != null && min > LSPOSED_MAX_CLASSIC_API) return ModuleFit.NEEDS_NEWER
        val touchesSystem = module.scope.any { it in FRAMEWORK || it in systemPackages }
        return if (touchesSystem) ModuleFit.LSPOSED_ONLY else ModuleFit.BOTH
    }

    fun patchFit(app: AppFacts): PatchFit =
        when {
            app.isPatched -> PatchFit.PATCHED
            app.isSystem -> PatchFit.SYSTEM_APP
            app.integritySensitive -> PatchFit.INTEGRITY_RISK
            else -> PatchFit.PATCHABLE
        }

    /** Scope apps a module targets that are installed, so the user sees what it would change. */
    fun installedScope(module: ModuleFacts, installed: Set<String>): List<String> =
        module.scope.filter { it in installed || it in FRAMEWORK }

    /**
     * Reads a scope written as a manifest string array or a `scope.list` file: one package per
     * line or comma, blanks and `#` comments ignored, duplicates dropped.
     */
    fun parseScope(raw: String): List<String> =
        raw.split('\n', ',')
            .map { it.substringBefore('#').trim() }
            .filter { it.matches(Regex("^[A-Za-z0-9_.]+$")) }
            .distinct()

    /** `xposedminversion` may be written as an int or text ("82", "93+"); anything else is unknown. */
    fun parseMinApi(raw: Any?): Int? =
        when (raw) {
            is Int -> raw
            is String -> Regex("^\\s*(\\d+)").find(raw)?.groupValues?.get(1)?.toIntOrNull()
            else -> null
        }

    /** Counts for the summary line on each tool's card. */
    fun moduleSummary(modules: List<ModuleFacts>, systemPackages: Set<String>): Map<ModuleFit, Int> =
        modules.groupingBy { moduleFit(it, systemPackages) }.eachCount()
}
