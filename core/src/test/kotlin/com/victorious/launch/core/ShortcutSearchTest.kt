package com.victorious.launch.core

import com.victorious.launch.core.search.ShortcutEntry
import com.victorious.launch.core.search.ShortcutSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutSearchTest {
    private val all =
        listOf(
            ShortcutEntry("1", "com.spotify.music", "Spotify", "Liked Songs", "Your liked songs"),
            ShortcutEntry("2", "com.spotify.music", "Spotify", "Discover Weekly"),
            ShortcutEntry("3", "com.Slack", "Slack", "#general"),
            ShortcutEntry("4", "com.google.android.apps.maps", "Maps", "Home", "Directions home"),
            ShortcutEntry("4", "com.google.android.apps.maps", "Maps", "Home", "Directions home"),
        )

    @Test
    fun matchesShortAndLongLabels() {
        assertEquals(listOf("Liked Songs"), ShortcutSearch.rank(all, "liked").map { it.label })
        assertEquals(listOf("Home"), ShortcutSearch.rank(all, "directions").map { it.label })
        assertEquals("Discover Weekly", ShortcutSearch.rank(all, "disc").first().label)
    }

    @Test
    fun appNamePlusShortcut() {
        val hits = ShortcutSearch.rank(all, "spotify")
        assertEquals(setOf("Liked Songs", "Discover Weekly"), hits.map { it.label }.toSet())
    }

    @Test
    fun shortQueriesAndDuplicates() {
        assertTrue(ShortcutSearch.rank(all, "h").isEmpty())
        assertEquals(1, ShortcutSearch.rank(all, "home").size)
        assertEquals(1, ShortcutSearch.rank(all, "spotify", limit = 1).size)
    }

    @Test
    fun boostReordersOnlyMatches() {
        val plain = ShortcutSearch.rank(all, "spotify").map { it.key }
        val boosted = ShortcutSearch.rank(all, "spotify", boost = { if (it == plain.last()) 5000 else 0 }).map { it.key }
        assertEquals(plain.last(), boosted.first())
        assertTrue(ShortcutSearch.rank(all, "zzz", boost = { 9999 }).isEmpty())
    }
}
