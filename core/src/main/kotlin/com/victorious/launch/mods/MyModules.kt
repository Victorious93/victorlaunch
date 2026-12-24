package com.victorious.launch.mods

/**
 * The "My modules" screen: every Xposed module on the phone, with your own (Victorious) ones
 * first, plus root modules when a privileged listing of /data/adb/modules is available.
 */
object MyModules {
    /** Package prefixes of the Victorious fleet; a module under one of these is marked Yours. */
    val YOUR_PREFIXES: List<String> = listOf("com.victorious.", "ai.victorious.", "ai.droidcommand.")

    fun isYours(packageName: String): Boolean = YOUR_PREFIXES.any { packageName.startsWith(it) }

    /** Yours first, then by name. With [yoursOnly], only yours. */
    fun order(modules: List<ModuleFacts>, yoursOnly: Boolean): List<ModuleFacts> =
        modules
            .filter { !yoursOnly || isYours(it.packageName) }
            .sortedWith(compareBy<ModuleFacts>({ !isYours(it.packageName) }, { it.label.lowercase() }))

    /**
     * Folder names from `ls /data/adb/modules`. Null when the listing failed (no root, Shizuku
     * off, or Android refused: the shell user cannot read /data/adb).
     */
    fun parseRootModules(ok: Boolean, output: String): List<String>? {
        if (!ok) return null
        val lower = output.lowercase()
        if (lower.startsWith("error") || "permission denied" in lower || "no such file" in lower) return null
        return output.split('\n', ' ', '\t').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith(".") }.distinct().sorted()
    }
}
