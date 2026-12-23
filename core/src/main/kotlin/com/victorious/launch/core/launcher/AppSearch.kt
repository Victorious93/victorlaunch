package com.victorious.launch.core.launcher

data class SearchableApp(
    val packageName: String,
    val label: String,
    val component: String = "",
)

object AppSearch {
    /** Substring filter kept for callers that want exact containment. */
    fun filter(apps: List<SearchableApp>, query: String): List<SearchableApp> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return apps
        return apps.filter { app ->
            app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q) ||
                app.component.lowercase().contains(q)
        }
    }

    /**
     * Fuzzy score, higher is better, 0 = no match. Order of preference:
     * label prefix > word prefix > initials > label substring > subsequence > package hit.
     */
    fun score(app: SearchableApp, query: String): Int {
        val q = fold(query.trim()).filterNot { it.isWhitespace() }
        if (q.isEmpty()) return 1
        val label = fold(app.label)
        val compact = label.filterNot { it.isWhitespace() }
        if (compact.startsWith(q)) return 1000 - compact.length
        // Words split on spaces and punctuation, and on lower-to-upper case changes, so "YouTube"
        // has words "you" and "tube" (initials "yt") and "WhatsApp" has "whats" and "app".
        val words = fold(splitCamel(app.label)).split(' ', '-', '_', '.').filter { it.isNotEmpty() }
        if (words.any { it.startsWith(q) }) return 800 - compact.length
        val initials = words.joinToString("") { it.take(1) }
        if (q.length >= 2 && initials.startsWith(q)) return 700 - compact.length
        if (compact.contains(q)) return 600 - compact.indexOf(q)
        val gaps = subsequenceGaps(compact, q)
        if (gaps >= 0) return (500 - gaps * 10 - compact.length).coerceAtLeast(101)
        if (app.packageName.lowercase().contains(q)) return 100
        return 0
    }

    /**
     * Ranked fuzzy results; blank query returns the input order. [boost] adds points per app (for
     * "rank by what you use") but never brings in an app that does not match.
     */
    fun fuzzy(apps: List<SearchableApp>, query: String, boost: (SearchableApp) -> Int = { 0 }): List<SearchableApp> {
        if (query.isBlank()) return apps
        return apps
            .map { it to score(it, query) }
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Pair<SearchableApp, Int>> { it.second + boost(it.first) }.thenBy { it.first.label.lowercase() },
            )
            .map { it.first }
    }

    /**
     * Lower case with accents removed, so "cafe" finds "Café" and "pokemon" finds "Pokémon".
     * Letters that don't decompose (like "ø" or "ß") stay as they are.
     */
    fun fold(s: String): String =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase()

    private val COMBINING_MARKS = Regex("\\p{Mn}+")

    /** Puts a space where a lower-case letter or digit is followed by an upper-case letter. */
    private fun splitCamel(s: String): String {
        val out = StringBuilder(s.length + 4)
        for (i in s.indices) {
            val c = s[i]
            if (i > 0 && c.isUpperCase() && (s[i - 1].isLowerCase() || s[i - 1].isDigit())) out.append(' ')
            out.append(c)
        }
        return out.toString()
    }

    /** -1 when [q] is not a subsequence of [s]; otherwise the number of skipped chars between hits. */
    private fun subsequenceGaps(s: String, q: String): Int {
        var i = 0
        var gaps = 0
        var started = false
        for (c in s) {
            if (i < q.length && c == q[i]) {
                i++
                started = true
            } else if (started && i < q.length) {
                gaps++
            }
        }
        return if (i == q.length) gaps else -1
    }
}
