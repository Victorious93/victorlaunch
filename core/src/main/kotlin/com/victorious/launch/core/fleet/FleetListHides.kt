package com.victorious.launch.core.fleet

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Fleet apps the user removed from the install lists (the Fleet page's "Get more fleet apps"
 * card and the Install / Update screen). Only the lists change: the feed is not edited, and an
 * app the user removed is still pinned, so it installs again once the user brings it back.
 * "Refresh list" ([restoreAll]) brings every removed app back.
 *
 * Kept as package names, so one entry hides the app on both screens.
 */
object FleetListHides {
    const val MAX_ENTRIES = 200

    private val packageName = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return try {
            json.decodeFromString(ListSerializer(String.serializer()), raw)
                .map { it.trim() }
                .filter { packageName.matches(it) }
                .take(MAX_ENTRIES)
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun encode(hidden: Set<String>): String =
        json.encodeToString(ListSerializer(String.serializer()), hidden.sorted().take(MAX_ENTRIES))

    /** Adds every package of one app; names that are not package names are ignored. */
    fun hide(hidden: Set<String>, packages: Collection<String>): Set<String> =
        (hidden + packages.map { it.trim() }.filter { packageName.matches(it) }).let {
            if (it.size > MAX_ENTRIES) hidden else it
        }

    fun restoreAll(): Set<String> = emptySet()

    /** True when any of the app's packages was removed from the list. */
    fun isHidden(hidden: Set<String>, packages: Collection<String>): Boolean = packages.any { it in hidden }

    /** How many of [apps] (each a list of its packages) are hidden. */
    fun hiddenCount(hidden: Set<String>, apps: Collection<Collection<String>>): Int = apps.count { isHidden(hidden, it) }
}
