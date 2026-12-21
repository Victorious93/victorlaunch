package com.victorious.launch.core.search

import com.victorious.launch.core.command.CommandCodec

/** Extra rows the drawer shows above app results for a query. */
sealed class SearchExtra {
    data class Calculation(val expression: String, val result: String) : SearchExtra()

    data class UnitConversion(val text: String, val result: String) : SearchExtra()

    data class Web(val query: String) : SearchExtra()
}

data class SearchExtrasConfig(
    val calculator: Boolean = true,
    val webFallback: Boolean = true,
)

object SearchExtras {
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
        if (config.webFallback) out += SearchExtra.Web(q)
        return out
    }
}
