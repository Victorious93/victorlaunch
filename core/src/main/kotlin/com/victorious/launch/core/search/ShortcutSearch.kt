package com.victorious.launch.core.search

import com.victorious.launch.core.launcher.AppSearch
import com.victorious.launch.core.launcher.SearchableApp

/**
 * App shortcuts in drawer search, Sesame style: a Spotify playlist, a Slack channel or a Maps
 * destination that the app itself publishes as a launcher shortcut. [key] is unique per shortcut
 * and profile so the UI can find the system ShortcutInfo again.
 */
data class ShortcutEntry(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val label: String,
    val longLabel: String = "",
)

object ShortcutSearch {
    const val DEFAULT_LIMIT = 4
    const val MIN_QUERY = 2

    /** Best score across the short label, the long label and "App label + short label". 0 = no match. */
    fun score(e: ShortcutEntry, query: String): Int {
        val q = query.trim()
        if (q.length < MIN_QUERY) return 0
        fun s(text: String) = if (text.isBlank()) 0 else AppSearch.score(SearchableApp("", text), q)
        val short = s(e.label)
        val long = (s(e.longLabel) - 50).coerceAtLeast(0)
        val combined = (s("${e.appLabel} ${e.label}") - 100).coerceAtLeast(0)
        return maxOf(short, long, combined)
    }

    /**
     * Ranked shortcuts for [query]. [boost] adds to a shortcut's score by key, for "rank by what
     * you use"; it never brings a non-matching shortcut in.
     */
    fun rank(
        entries: List<ShortcutEntry>,
        query: String,
        limit: Int = DEFAULT_LIMIT,
        boost: (String) -> Int = { 0 },
    ): List<ShortcutEntry> {
        if (limit <= 0) return emptyList()
        return entries
            .asSequence()
            .distinctBy { it.key }
            .map { it to score(it, query) }
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Pair<ShortcutEntry, Int>> { it.second + boost(it.first.key) }
                    .thenBy { it.first.label.lowercase() },
            )
            .take(limit)
            .map { it.first }
            .toList()
    }
}
