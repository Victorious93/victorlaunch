package com.victorious.launch.core

import com.victorious.launch.core.launcher.AppSearch
import com.victorious.launch.core.launcher.SearchableApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchFoldTest {
    private val cafe = SearchableApp("a.cafe", "Café Rio")
    private val poke = SearchableApp("a.poke", "Pokémon GO")
    private val yt = SearchableApp("a.yt", "YouTube")
    private val wa = SearchableApp("a.wa", "WhatsApp")
    private val ytm = SearchableApp("a.ytm", "YouTube Music")

    @Test
    fun accentsDoNotStopAMatch() {
        assertEquals(listOf(cafe), AppSearch.fuzzy(listOf(cafe, poke), "cafe"))
        assertEquals(listOf(poke), AppSearch.fuzzy(listOf(cafe, poke), "pokemon"))
        // Typing the accent still works.
        assertEquals(listOf(cafe), AppSearch.fuzzy(listOf(cafe, poke), "café"))
    }

    @Test
    fun capitalLettersInsideANameCountAsWordStarts() {
        assertEquals(listOf(yt, ytm), AppSearch.fuzzy(listOf(wa, ytm, yt), "yt"))
        assertEquals(wa, AppSearch.fuzzy(listOf(yt, wa), "app").first())
        assertEquals(ytm, AppSearch.fuzzy(listOf(yt, ytm), "ytm").first())
    }

    @Test
    fun labelPrefixStillRanksAboveInitials() {
        val youth = SearchableApp("a.youth", "Ytrack")
        assertTrue(AppSearch.score(youth, "yt") > AppSearch.score(yt, "yt"))
    }
}
