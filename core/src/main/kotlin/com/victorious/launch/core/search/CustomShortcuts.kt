package com.victorious.launch.core.search

import com.victorious.launch.core.launcher.AppSearch
import com.victorious.launch.core.launcher.SearchableApp
import java.net.URLEncoder

/**
 * Your own search shortcuts, Sesame style: a name you type in drawer search and the link it opens.
 * A link may hold one `%s`; then "name more words" opens it with the extra words filled in
 * (for example `yt` → `https://m.youtube.com/results?search_query=%s`).
 *
 * Stored as `name<TAB>link` lines. Only a few plain link kinds are allowed, so a shortcut can't be
 * used to start a hidden app component or read a local file.
 */
data class CustomShortcut(val name: String, val link: String)

data class ShortcutHit(val shortcut: CustomShortcut, val uri: String, val extra: String)

object CustomShortcuts {
    const val MAX = 50
    const val MAX_NAME = 40
    const val MAX_LINK = 2000

    /** Lower-case schemes a link may use. `intent:`, `file:`, `content:` and `javascript:` are refused. */
    val SCHEMES = setOf("https", "http", "mailto", "tel", "sms", "smsto", "geo", "market")

    /** Why [link] can't be saved, or null when it can. */
    fun problem(name: String, link: String): String? {
        val n = name.trim()
        val l = link.trim()
        return when {
            n.isEmpty() -> "Give it a name"
            n.length > MAX_NAME -> "Keep the name under $MAX_NAME letters"
            n.any { it == '\t' || it == '\n' } -> "The name can't hold tabs or line breaks"
            l.isEmpty() -> "Add a link"
            l.length > MAX_LINK -> "That link is too long"
            l.any { it.isWhitespace() } -> "A link can't hold spaces"
            l.split("%s").size > 2 -> "Use %s at most once"
            scheme(l) !in SCHEMES -> "Start the link with https://, mailto:, tel:, geo: or market://"
            scheme(l).startsWith("http") && host(l).isEmpty() -> "Add a site after https://"
            else -> null
        }
    }

    fun isValid(s: CustomShortcut): Boolean = problem(s.name, s.link) == null

    fun encode(list: List<CustomShortcut>): String =
        list.filter(::isValid).take(MAX).joinToString("\n") { "${it.name.trim()}\t${it.link.trim()}" }

    /** Tolerant: bad lines are skipped, a repeated name keeps the first one. */
    fun decode(raw: String?): List<CustomShortcut> {
        if (raw.isNullOrBlank()) return emptyList()
        val seen = HashSet<String>()
        return raw.lineSequence()
            .mapNotNull { line ->
                val tab = line.indexOf('\t')
                if (tab <= 0) return@mapNotNull null
                CustomShortcut(line.substring(0, tab).trim(), line.substring(tab + 1).trim())
            }
            .filter { isValid(it) && seen.add(it.name.lowercase()) }
            .take(MAX)
            .toList()
    }

    /** Adds or replaces (same name, any case) and keeps the list at [MAX]. */
    fun upsert(list: List<CustomShortcut>, s: CustomShortcut): List<CustomShortcut> {
        val clean = CustomShortcut(s.name.trim(), s.link.trim())
        if (!isValid(clean)) return list
        val rest = list.filterNot { it.name.equals(clean.name, ignoreCase = true) }
        return (rest + clean).take(MAX)
    }

    fun remove(list: List<CustomShortcut>, name: String): List<CustomShortcut> =
        list.filterNot { it.name.equals(name.trim(), ignoreCase = true) }

    /**
     * Shortcuts for [query]. A query that starts with a shortcut's full name followed by a space
     * fills that shortcut's `%s` with the rest; otherwise names are matched like app labels.
     */
    fun search(list: List<CustomShortcut>, query: String, limit: Int = 3): List<ShortcutHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val lower = q.lowercase()
        val exact =
            list.filter { it.link.contains("%s") && lower.startsWith(it.name.lowercase() + " ") }
                .mapNotNull { s ->
                    val extra = q.substring(s.name.length).trim()
                    if (extra.isEmpty()) null else ShortcutHit(s, fill(s.link, extra), extra)
                }
        if (exact.isNotEmpty()) return exact.take(limit)
        return list
            .map { it to AppSearch.score(SearchableApp(packageName = "", label = it.name), q) }
            .filter { it.second > 100 }
            .sortedWith(compareByDescending<Pair<CustomShortcut, Int>> { it.second }.thenBy { it.first.name.lowercase() })
            .take(limit)
            .map { (s, _) -> ShortcutHit(s, fill(s.link, ""), "") }
    }

    /** Puts [words] in place of `%s`, encoded; with no words the `%s` is dropped. */
    fun fill(link: String, words: String): String {
        if (!link.contains("%s")) return link
        val encoded = if (words.isBlank()) "" else URLEncoder.encode(words.trim(), "UTF-8").replace("+", "%20")
        return link.replace("%s", encoded)
    }

    private fun scheme(link: String): String {
        val colon = link.indexOf(':')
        if (colon <= 0) return ""
        val s = link.substring(0, colon)
        return if (s.all { it.isLetterOrDigit() || it == '+' || it == '.' || it == '-' }) s.lowercase() else ""
    }

    private fun host(link: String): String {
        val start = link.indexOf("://")
        if (start < 0) return ""
        val rest = link.substring(start + 3)
        return rest.takeWhile { it != '/' && it != '?' && it != '#' }.substringAfterLast('@')
    }
}
