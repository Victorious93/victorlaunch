package com.victorious.launch.core.launcher

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Nova-style per-app edits: one app's icon taken from any installed icon pack, and/or a custom
 * label. Keyed by package name. Both fields are optional; an override with neither is dropped.
 */
@Serializable
data class IconOverride(
    val packPackage: String? = null,
    val drawable: String? = null,
    val label: String? = null,
) {
    val hasIcon: Boolean get() = !packPackage.isNullOrBlank() && !drawable.isNullOrBlank()
}

object IconOverrides {
    const val MAX_LABEL = 40
    private val drawableName = Regex("^[a-z0-9_]{1,128}$")
    private val packageName = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), IconOverride.serializer())

    /** Trims and validates; null when nothing usable is left. */
    fun clean(o: IconOverride): IconOverride? {
        val label = o.label?.trim()?.replace(Regex("\\s+"), " ")?.take(MAX_LABEL)?.ifBlank { null }
        val pack = o.packPackage?.trim()?.takeIf { packageName.matches(it) }
        val drawable = o.drawable?.trim()?.takeIf { drawableName.matches(it) }
        val withIcon = pack != null && drawable != null
        if (!withIcon && label == null) return null
        return IconOverride(if (withIcon) pack else null, if (withIcon) drawable else null, label)
    }

    fun set(all: Map<String, IconOverride>, pkg: String, o: IconOverride?): Map<String, IconOverride> {
        val c = o?.let { clean(it) }
        return if (c == null) all - pkg else all + (pkg to c)
    }

    fun encode(all: Map<String, IconOverride>): String =
        json.encodeToString(serializer, all.mapNotNull { (k, v) -> clean(v)?.let { k to it } }.toMap().toSortedMap())

    /** Tolerant: bad JSON gives no overrides; bad entries are dropped. */
    fun decode(raw: String?): Map<String, IconOverride> {
        if (raw.isNullOrBlank()) return emptyMap()
        val parsed =
            try {
                json.decodeFromString(serializer, raw)
            } catch (_: Exception) {
                return emptyMap()
            }
        return parsed.mapNotNull { (k, v) -> if (packageName.matches(k)) clean(v)?.let { k to it } else null }.toMap()
    }

    /** Icon names to show in the picker: filtered by [query] (words in any order), best first. */
    fun filterDrawables(names: Collection<String>, query: String, limit: Int = 300): List<String> {
        val words = query.trim().lowercase().split(Regex("[\\s_]+")).filter { it.isNotEmpty() }
        val distinct = names.distinct()
        val matched = if (words.isEmpty()) distinct.sorted() else distinct.filter { n -> words.all { n.contains(it) } }
            .sortedWith(compareBy<String> { n -> if (words.isNotEmpty() && n.startsWith(words.first())) 0 else 1 }.thenBy { it })
        return matched.take(limit)
    }
}
