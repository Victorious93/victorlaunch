package com.victorious.launch.core.search

import com.victorious.launch.core.launcher.AppSearch
import com.victorious.launch.core.launcher.SearchableApp

/** One phone row read from the system contacts provider. Never stored or logged. */
data class ContactRow(
    val contactId: Long,
    val lookupKey: String,
    val name: String,
    val phone: String,
)

/** A contact to show in drawer search, with its first matching phone number. */
data class ContactHit(
    val contactId: Long,
    val lookupKey: String,
    val name: String,
    val phone: String,
)

object ContactSearch {
    const val DEFAULT_LIMIT = 3
    private const val MIN_DIGITS = 3

    /** Digits only, so "+1 (555) 010-2000" and "15550102000" compare equal. */
    fun digits(s: String): String = s.filter { it.isDigit() }

    /** True when [query] reads as a phone number fragment rather than a name. */
    fun isNumberQuery(query: String): Boolean {
        val q = query.trim()
        return digits(q).length >= MIN_DIGITS && q.all { it.isDigit() || it in "+-() ." }
    }

    fun score(row: ContactRow, query: String): Int {
        val q = query.trim()
        if (q.isEmpty()) return 0
        if (isNumberQuery(q)) {
            val d = digits(q)
            val p = digits(row.phone)
            return when {
                p.endsWith(d) -> 500
                p.contains(d) -> 400
                else -> 0
            }
        }
        return AppSearch.score(SearchableApp(packageName = "", label = row.name), q)
    }

    /** Best match per contact, best first, at most [limit]. Ties sort by name. */
    fun rank(rows: List<ContactRow>, query: String, limit: Int = DEFAULT_LIMIT): List<ContactHit> {
        if (query.isBlank() || limit <= 0) return emptyList()
        return rows
            .asSequence()
            .filter { it.name.isNotBlank() || it.phone.isNotBlank() }
            .map { it to score(it, query) }
            .filter { it.second > 0 }
            .groupBy { it.first.contactId }
            .map { (_, list) -> list.maxByOrNull { it.second }!! }
            .sortedWith(compareByDescending<Pair<ContactRow, Int>> { it.second }.thenBy { it.first.name.lowercase() })
            .take(limit)
            .map { (r, _) -> ContactHit(r.contactId, r.lookupKey, r.name.ifBlank { r.phone }, r.phone) }
    }
}
