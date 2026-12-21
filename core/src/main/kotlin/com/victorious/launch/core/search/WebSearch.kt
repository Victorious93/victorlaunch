package com.victorious.launch.core.search

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Web search fallback for drawer search. Nothing leaves the phone until the user taps the
 * "Search the web" row; then the query opens in the browser on the chosen engine.
 * [SYSTEM] hands the query to Android's ACTION_WEB_SEARCH instead of a URL.
 */
enum class WebSearchEngine(val id: String, val title: String, val template: String?) {
    DUCKDUCKGO("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BRAVE("brave", "Brave Search", "https://search.brave.com/search?q=%s"),
    STARTPAGE("startpage", "Startpage", "https://www.startpage.com/do/search?query=%s"),
    GOOGLE("google", "Google", "https://www.google.com/search?q=%s"),
    BING("bing", "Bing", "https://www.bing.com/search?q=%s"),
    ECOSIA("ecosia", "Ecosia", "https://www.ecosia.org/search?q=%s"),
    KAGI("kagi", "Kagi", "https://kagi.com/search?q=%s"),
    WIKIPEDIA("wikipedia", "Wikipedia", "https://en.wikipedia.org/w/index.php?search=%s"),
    SYSTEM("system", "Phone's default search app", null),
    CUSTOM("custom", "Custom", null),
    ;

    companion object {
        val DEFAULT = DUCKDUCKGO

        fun parse(id: String?): WebSearchEngine = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

object WebSearch {
    const val PLACEHOLDER = "%s"

    /** A custom template must be https, name a host, and contain exactly one %s. */
    fun isValidTemplate(template: String?): Boolean {
        val t = template?.trim() ?: return false
        if (!t.startsWith("https://")) return false
        if (t.split(PLACEHOLDER).size != 2) return false
        val host = t.removePrefix("https://").substringBefore('/').substringBefore('?')
        return host.contains('.') && !host.contains('@') && host.none { it.isWhitespace() }
    }

    /**
     * The URL to open, or null when the engine is [WebSearchEngine.SYSTEM] (use ACTION_WEB_SEARCH),
     * the query is blank, or a custom template is not valid.
     */
    fun url(engine: WebSearchEngine, query: String, customTemplate: String? = null): String? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val template =
            when (engine) {
                WebSearchEngine.SYSTEM -> return null
                WebSearchEngine.CUSTOM -> customTemplate?.trim()?.takeIf { isValidTemplate(it) } ?: return null
                else -> engine.template ?: return null
            }
        val encoded = URLEncoder.encode(q, StandardCharsets.UTF_8.name()).replace("+", "%20")
        return template.replace(PLACEHOLDER, encoded)
    }
}
