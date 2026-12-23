package com.victorious.launch.core.perapp

/**
 * Settings per app: Android global or secure settings that VictorLaunch changes while one app
 * is open and puts back when you come home. The idea is Geto's (JackEblan/Geto, GPL-3.0); this
 * is VictorLaunch's own code, driven from the launcher instead of from shortcuts.
 *
 * Pure Kotlin, unit-tested. The app side only reads and writes through WRITE_SECURE_SETTINGS.
 */
enum class PerAppNamespace { GLOBAL, SECURE }

data class PerAppOption(val value: String, val label: String)

data class PerAppSetting(
    val id: String,
    val title: String,
    val summary: String,
    val namespace: PerAppNamespace,
    /** Every key is set to the chosen value (animation scale has three). */
    val keys: List<String>,
    val options: List<PerAppOption>,
    /** Written back when a key had no value before VictorLaunch changed it. */
    val defaultValue: String,
    /** Shown under the setting when it is changed. */
    val warning: String? = null,
)

data class PerAppWrite(val namespace: PerAppNamespace, val key: String, val value: String)

/** One key VictorLaunch changed: what it was before and what VictorLaunch set it to. */
data class PerAppSnapEntry(val namespace: PerAppNamespace, val key: String, val before: String?, val applied: String)

data class PerAppSnapshot(val packageName: String, val entries: List<PerAppSnapEntry>)

data class PerAppPlan(val writes: List<PerAppWrite>, val snapshot: PerAppSnapshot)

object PerAppSettings {
    private const val SHIZUKU_NOTE =
        "If you started Shizuku over USB or wireless debugging, turning this off stops Shizuku until you start it again. VictorLaunch still puts the setting back."

    private val OFF_ON = listOf(PerAppOption("0", "Off"), PerAppOption("1", "On"))

    val ALL: List<PerAppSetting> =
        listOf(
            PerAppSetting(
                id = "dev_options",
                title = "Developer options",
                summary = "Some banking and game apps refuse to run while this is on.",
                namespace = PerAppNamespace.GLOBAL,
                keys = listOf("development_settings_enabled"),
                options = OFF_ON,
                defaultValue = "0",
                warning = SHIZUKU_NOTE,
            ),
            PerAppSetting(
                id = "usb_debugging",
                title = "USB debugging",
                summary = "Often checked together with developer options.",
                namespace = PerAppNamespace.GLOBAL,
                keys = listOf("adb_enabled"),
                options = OFF_ON,
                defaultValue = "0",
                warning = SHIZUKU_NOTE,
            ),
            PerAppSetting(
                id = "wireless_debugging",
                title = "Wireless debugging",
                summary = "ADB over Wi-Fi.",
                namespace = PerAppNamespace.GLOBAL,
                keys = listOf("adb_wifi_enabled"),
                options = OFF_ON,
                defaultValue = "0",
                warning = SHIZUKU_NOTE,
            ),
            PerAppSetting(
                id = "animations",
                title = "Animation speed",
                summary = "Window, transition and animator scale together.",
                namespace = PerAppNamespace.GLOBAL,
                keys = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale"),
                options = listOf(PerAppOption("0", "Off"), PerAppOption("0.5", "Fast"), PerAppOption("1", "Normal")),
                defaultValue = "1",
            ),
            PerAppSetting(
                id = "stay_awake",
                title = "Stay awake while charging",
                summary = "Screen stays on while plugged in.",
                namespace = PerAppNamespace.GLOBAL,
                keys = listOf("stay_on_while_plugged_in"),
                // 7 = AC | USB | wireless, as in DevOptions.
                options = listOf(PerAppOption("0", "Off"), PerAppOption("7", "On")),
                defaultValue = "0",
            ),
            PerAppSetting(
                id = "heads_up",
                title = "Pop-up notifications",
                summary = "Heads-up banners over the app. Off is handy for games and video.",
                namespace = PerAppNamespace.GLOBAL,
                keys = listOf("heads_up_notifications_enabled"),
                options = OFF_ON,
                defaultValue = "1",
            ),
        )

    private val BY_ID = ALL.associateBy { it.id }

    private val PACKAGE_RE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val KEY_RE = Regex("^[a-z0-9_.]{1,64}$")
    private val VALUE_RE = Regex("^[A-Za-z0-9_.-]{1,32}$")
    private const val NONE = "~"

    fun byId(id: String): PerAppSetting? = BY_ID[id]

    fun isValidPackage(packageName: String): Boolean = PACKAGE_RE.matches(packageName)

    /** A choice is valid only when the setting exists and offers that value. */
    fun isValidChoice(settingId: String, value: String): Boolean =
        BY_ID[settingId]?.options?.any { it.value == value } == true

    // ---- Profiles: package -> (setting id -> value) ----

    fun decodeProfiles(raw: String?): Map<String, Map<String, String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, Map<String, String>>()
        for (line in raw.lineSequence()) {
            val pkg = line.substringBefore('|', "").trim()
            if (!isValidPackage(pkg)) continue
            val choices = LinkedHashMap<String, String>()
            line.substringAfter('|', "").split(',').forEach { pair ->
                val id = pair.substringBefore('=', "").trim()
                val value = pair.substringAfter('=', "").trim()
                if (isValidChoice(id, value)) choices[id] = value
            }
            if (choices.isNotEmpty()) out[pkg] = choices
        }
        return out
    }

    fun encodeProfiles(profiles: Map<String, Map<String, String>>): String =
        profiles.entries
            .filter { isValidPackage(it.key) }
            .mapNotNull { (pkg, choices) ->
                val body = choices.filter { (id, v) -> isValidChoice(id, v) }.entries.joinToString(",") { "${it.key}=${it.value}" }
                if (body.isEmpty()) null else "$pkg|$body"
            }.joinToString("\n")

    /** Sets or (with null) clears one setting for one app. */
    fun withChoice(
        profiles: Map<String, Map<String, String>>,
        packageName: String,
        settingId: String,
        value: String?,
    ): Map<String, Map<String, String>> {
        if (!isValidPackage(packageName) || BY_ID[settingId] == null) return profiles
        if (value != null && !isValidChoice(settingId, value)) return profiles
        val next = LinkedHashMap(profiles)
        val choices = LinkedHashMap(profiles[packageName].orEmpty())
        if (value == null) choices.remove(settingId) else choices[settingId] = value
        if (choices.isEmpty()) next.remove(packageName) else next[packageName] = choices
        return next
    }

    // ---- Apply and restore ----

    /**
     * What to write when [packageName] opens. Keys already at the wanted value are left alone
     * and not recorded, so coming home changes nothing for them.
     */
    fun planApply(
        packageName: String,
        choices: Map<String, String>,
        read: (PerAppNamespace, String) -> String?,
    ): PerAppPlan {
        val writes = ArrayList<PerAppWrite>()
        val entries = ArrayList<PerAppSnapEntry>()
        for ((id, value) in choices) {
            val setting = BY_ID[id] ?: continue
            if (!isValidChoice(id, value)) continue
            for (key in setting.keys) {
                val before = read(setting.namespace, key)?.trim()
                if (sameValue(before, value)) continue
                // A value VictorLaunch could not write back safely is left untouched.
                if (before != null && !VALUE_RE.matches(before)) continue
                writes += PerAppWrite(setting.namespace, key, value)
                entries += PerAppSnapEntry(setting.namespace, key, before, value)
            }
        }
        return PerAppPlan(writes, PerAppSnapshot(packageName, entries))
    }

    /**
     * What to write when you come home. A key you changed yourself while the app was open
     * (it no longer holds the value VictorLaunch set) keeps your change.
     */
    fun planRestore(
        snapshot: PerAppSnapshot,
        read: (PerAppNamespace, String) -> String?,
    ): List<PerAppWrite> =
        snapshot.entries.mapNotNull { e ->
            val now = read(e.namespace, e.key)?.trim()
            if (!sameValue(now, e.applied)) return@mapNotNull null
            val back = e.before ?: defaultFor(e.key) ?: return@mapNotNull null
            PerAppWrite(e.namespace, e.key, back)
        }

    private fun defaultFor(key: String): String? = ALL.firstOrNull { key in it.keys }?.defaultValue

    /** "1" and "1.0" are the same animation scale. */
    fun sameValue(a: String?, b: String?): Boolean {
        if (a == null || b == null) return a == b
        if (a == b) return true
        val x = a.toDoubleOrNull() ?: return false
        val y = b.toDoubleOrNull() ?: return false
        return x == y
    }

    fun encodeSnapshot(snapshot: PerAppSnapshot): String =
        buildString {
            append(snapshot.packageName)
            snapshot.entries.forEach { e ->
                append('\n').append(e.namespace.name).append('|').append(e.key).append('|')
                    .append(e.before ?: NONE).append('|').append(e.applied)
            }
        }

    fun decodeSnapshot(raw: String?): PerAppSnapshot? {
        if (raw.isNullOrBlank()) return null
        val lines = raw.lines()
        val pkg = lines.first().trim()
        if (!isValidPackage(pkg)) return null
        val entries =
            lines.drop(1).mapNotNull { line ->
                val parts = line.split('|')
                if (parts.size != 4) return@mapNotNull null
                val ns = PerAppNamespace.entries.firstOrNull { it.name == parts[0] } ?: return@mapNotNull null
                val key = parts[1]
                if (!KEY_RE.matches(key)) return@mapNotNull null
                val before = parts[2].takeIf { it != NONE }
                if (before != null && !VALUE_RE.matches(before)) return@mapNotNull null
                if (!VALUE_RE.matches(parts[3])) return@mapNotNull null
                // Only keys from the catalog are ever written back.
                if (ALL.none { key in it.keys && it.namespace == ns }) return@mapNotNull null
                PerAppSnapEntry(ns, key, before, parts[3])
            }
        return PerAppSnapshot(pkg, entries)
    }

    /** Short line for a menu or list, like "Developer options off, Animation speed fast". */
    fun describe(choices: Map<String, String>): String =
        choices.mapNotNull { (id, v) ->
            val s = BY_ID[id] ?: return@mapNotNull null
            val label = s.options.firstOrNull { it.value == v }?.label ?: return@mapNotNull null
            "${s.title} ${label.lowercase()}"
        }.joinToString(", ")
}
