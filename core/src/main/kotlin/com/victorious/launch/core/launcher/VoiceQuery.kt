package com.victorious.launch.core.launcher

/** What a phrase spoken into drawer search asks for. */
sealed interface VoiceQuery {
    /** "open spotify": search, then open the top match (normal launch, so locked apps still ask). */
    data class Open(val query: String) : VoiceQuery

    /** "command reboot" / "run command logcat": put `>query` in search so the palette offers it. Never runs anything. */
    data class Command(val query: String) : VoiceQuery

    /** Anything else: plain drawer search. */
    data class Search(val query: String) : VoiceQuery
}

object VoiceQueryParser {
    private val COMMAND_PREFIXES = listOf("run command", "run the command", "command")
    private val OPEN_PREFIXES = listOf("open up", "go to", "open", "launch", "start")
    private val SEARCH_PREFIXES = listOf("search for", "look for", "search", "find")

    private fun stripPrefix(t: String, prefixes: List<String>): String? =
        prefixes.firstOrNull { t == it || t.startsWith("$it ") }?.let { t.removePrefix(it).trim() }

    fun parse(text: String): VoiceQuery? {
        val t = text.trim().lowercase().replace(Regex("\\s+"), " ").trimEnd('.', '!', '?')
        if (t.isBlank()) return null
        stripPrefix(t, COMMAND_PREFIXES)?.let { return if (it.isBlank()) VoiceQuery.Command("") else VoiceQuery.Command(it) }
        stripPrefix(t, OPEN_PREFIXES)?.let {
            val q = it.removePrefix("the ").removeSuffix(" app").trim()
            return if (q.isBlank()) null else VoiceQuery.Open(q)
        }
        stripPrefix(t, SEARCH_PREFIXES)?.let { return if (it.isBlank()) null else VoiceQuery.Search(it) }
        return VoiceQuery.Search(t)
    }

    /** The text to put in the drawer search field for [q]. */
    fun searchText(q: VoiceQuery): String =
        when (q) {
            is VoiceQuery.Open -> q.query
            is VoiceQuery.Search -> q.query
            is VoiceQuery.Command -> ">" + q.query
        }
}
