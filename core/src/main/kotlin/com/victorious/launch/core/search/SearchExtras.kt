package com.victorious.launch.core.search

import com.victorious.launch.core.command.CommandCodec

/** Extra rows the drawer shows above app results for a query. */
sealed class SearchExtra {
    data class Calculation(val expression: String, val result: String) : SearchExtra()

    data class UnitConversion(val text: String, val result: String) : SearchExtra()

    data class Web(val query: String) : SearchExtra()

    /** Hand the query to VictorBots' own Ask a bot screen, only when tapped. */
    data class AskBot(val query: String) : SearchExtra()
}

data class SearchExtrasConfig(
    val calculator: Boolean = true,
    val webFallback: Boolean = true,
    /** VictorBots is installed and its Ask a bot screen can take the query. */
    val askBot: Boolean = false,
)

object SearchExtras {
    /** Longer text belongs in VictorBots itself, not a search box. */
    const val MAX_ASK_CHARS = 2_000

    fun forQuery(query: String, config: SearchExtrasConfig = SearchExtrasConfig()): List<SearchExtra> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        // "> ..." belongs to the command palette; never send it to a calculator or the web.
        if (CommandCodec.paletteQuery(q) != null) return emptyList()
        val out = mutableListOf<SearchExtra>()
        if (config.calculator) {
            UnitConverter.convert(q)?.let {
                out += SearchExtra.UnitConversion(it.text(), Calculator.format(it.result))
            }
            if (out.isEmpty()) {
                Calculator.evaluate(q)?.let { out += SearchExtra.Calculation(q, Calculator.format(it)) }
            }
        }
        if (config.askBot && q.length <= MAX_ASK_CHARS) out += SearchExtra.AskBot(q)
        if (config.webFallback) out += SearchExtra.Web(q)
        return out
    }
}
