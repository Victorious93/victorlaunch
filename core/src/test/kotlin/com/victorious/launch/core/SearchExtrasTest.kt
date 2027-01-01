package com.victorious.launch.core

import com.victorious.launch.core.search.Calculator
import com.victorious.launch.core.search.SearchExtra
import com.victorious.launch.core.search.SearchExtras
import com.victorious.launch.core.search.SearchExtrasConfig
import com.victorious.launch.core.search.UnitConverter
import com.victorious.launch.core.search.WebSearch
import com.victorious.launch.core.search.WebSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchExtrasTest {
    private fun calc(s: String) = Calculator.evaluate(s)?.let { Calculator.format(it) }

    @Test
    fun calculatorArithmetic() {
        assertEquals("4", calc("2+2"))
        assertEquals("14", calc("2 + 3 * 4"))
        assertEquals("20", calc("(2+3)*4"))
        assertEquals("0.3", calc("0.1+0.2"))
        assertEquals("1024", calc("2^10"))
        assertEquals("-4", calc("-2^2"))
        assertEquals("2", calc("17 % 5"))
        assertEquals("6", calc("12 ÷ 2"))
        assertEquals("6", calc("3 × 2"))
        assertEquals("12", calc("sqrt(144)"))
        assertEquals("2", calc("log(100)"))
        assertEquals("1", calc("=cos(0)"))
        assertEquals("6.28318530718", calc("2*pi"))
    }

    @Test
    fun calculatorIgnoresNonMath() {
        assertNull(calc("42"))
        assertNull(calc("-5"))
        assertNull(calc("spotify"))
        assertNull(calc("wi-fi"))
        assertNull(calc("2-step"))
        assertNull(calc("e-mail"))
        assertNull(calc("1/0"))
        assertNull(calc("sqrt(-1)"))
        assertNull(calc("(2+3"))
        assertNull(calc("2++"))
        assertNull(calc("1.2.3+1"))
    }

    @Test
    fun unitConversions() {
        assertEquals("5 km = 3.10685596119 mi", UnitConverter.convert("5 km to mi")?.text())
        assertEquals("100 °C = 212 °F", UnitConverter.convert("100 c to f")?.text())
        assertEquals("32 °F = 0 °C", UnitConverter.convert("32 fahrenheit in celsius")?.text())
        assertEquals("0 K = -273.15 °C", UnitConverter.convert("0 kelvin to c")?.text())
        assertEquals("1 GiB = 1073.741824 MB", UnitConverter.convert("1 gib to mb")?.text())
        assertEquals("12 in = 1 ft", UnitConverter.convert("12 in in ft")?.text())
        assertEquals("2 fl oz = 59.147059125 ml", UnitConverter.convert("2 fl oz to ml")?.text())
        assertEquals("60 mph = 96.56064 km/h", UnitConverter.convert("60 mph to km/h")?.text())
    }

    @Test
    fun unitConversionRejectsMismatches() {
        assertNull(UnitConverter.convert("5 km to kg"))
        assertNull(UnitConverter.convert("5 km to km"))
        assertNull(UnitConverter.convert("km to mi"))
        assertNull(UnitConverter.convert("5 parsecs to mi"))
        assertNull(UnitConverter.convert("open maps"))
    }

    @Test
    fun webSearchUrls() {
        assertEquals("https://duckduckgo.com/?q=pixel%20launcher", WebSearch.url(WebSearchEngine.DUCKDUCKGO, " pixel launcher "))
        assertEquals("https://www.google.com/search?q=a%26b%3Dc", WebSearch.url(WebSearchEngine.GOOGLE, "a&b=c"))
        assertNull(WebSearch.url(WebSearchEngine.SYSTEM, "x"))
        assertNull(WebSearch.url(WebSearchEngine.DUCKDUCKGO, "  "))
        assertEquals("https://s.example.org/q?x=hi", WebSearch.url(WebSearchEngine.CUSTOM, "hi", "https://s.example.org/q?x=%s"))
        assertNull(WebSearch.url(WebSearchEngine.CUSTOM, "hi", "http://s.example.org/q?x=%s"))
        assertEquals(WebSearchEngine.DUCKDUCKGO, WebSearchEngine.parse(null))
        assertEquals(WebSearchEngine.KAGI, WebSearchEngine.parse("kagi"))
    }

    @Test
    fun customTemplateValidation() {
        assertTrue(WebSearch.isValidTemplate("https://searx.example.net/search?q=%s"))
        assertFalse(WebSearch.isValidTemplate("https://searx.example.net/search"))
        assertFalse(WebSearch.isValidTemplate("https://a.b/%s/%s"))
        assertFalse(WebSearch.isValidTemplate("https://user@evil.example/%s"))
        assertFalse(WebSearch.isValidTemplate("javascript:%s"))
        assertFalse(WebSearch.isValidTemplate("https://localhost/?q=%s"))
    }

    @Test
    fun extrasForQuery() {
        assertEquals(
            listOf(SearchExtra.Calculation("2+2", "4"), SearchExtra.Web("2+2")),
            SearchExtras.forQuery("2+2"),
        )
        val u = SearchExtras.forQuery("5 km to mi")
        assertTrue(u.first() is SearchExtra.UnitConversion)
        assertEquals(listOf(SearchExtra.Web("spotify")), SearchExtras.forQuery("spotify"))
        assertEquals(emptyList<SearchExtra>(), SearchExtras.forQuery(">logcat"))
        assertEquals(emptyList<SearchExtra>(), SearchExtras.forQuery(""))
        assertEquals(
            listOf(SearchExtra.Calculation("2+2", "4")),
            SearchExtras.forQuery("2+2", SearchExtrasConfig(webFallback = false)),
        )
        assertEquals(
            listOf(SearchExtra.Web("2+2")),
            SearchExtras.forQuery("2+2", SearchExtrasConfig(calculator = false)),
        )
    }

    @Test
    fun askBotRow_onlyWhenVictorBotsCanTakeIt() {
        val on = SearchExtrasConfig(calculator = false, askBot = true)
        assertEquals(listOf(SearchExtra.AskBot("plan my week"), SearchExtra.Web("plan my week")), SearchExtras.forQuery("  plan my week ", on))
        assertEquals(listOf(SearchExtra.Web("plan my week")), SearchExtras.forQuery("plan my week", SearchExtrasConfig(calculator = false)))
        // The command palette and empty queries never reach a bot.
        assertEquals(emptyList<SearchExtra>(), SearchExtras.forQuery(">logcat", on))
        assertEquals(emptyList<SearchExtra>(), SearchExtras.forQuery("   ", on))
        val long = "a".repeat(SearchExtras.MAX_ASK_CHARS + 1)
        assertEquals(listOf(SearchExtra.Web(long)), SearchExtras.forQuery(long, on))
    }
}
