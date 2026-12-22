package com.victorious.launch.core

import com.victorious.launch.core.launcher.AppSearch
import com.victorious.launch.core.launcher.SearchableApp
import com.victorious.launch.core.search.UsageRank
import com.victorious.launch.core.search.UsageScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageRankTest {
    private val day = 86_400_000L

    @Test
    fun recordAndDecay() {
        var m = UsageRank.record(emptyMap(), "app:a", 0)
        m = UsageRank.record(m, "app:a", 0)
        assertEquals(2.0, m.getValue("app:a").score, 1e-9)
        assertEquals(1.0, UsageRank.decayed(m.getValue("app:a"), 14 * day), 1e-9)
        assertEquals(80, UsageRank.boost(m, "app:a", 0))
        assertEquals(0, UsageRank.boost(m, "app:b", 0))
        assertTrue(UsageRank.record(m, " ", 0) == m)
    }

    @Test
    fun boostIsCapped() {
        var m = emptyMap<String, UsageScore>()
        repeat(100) { m = UsageRank.record(m, "k", 0) }
        assertEquals(UsageRank.MAX_BOOST, UsageRank.boost(m, "k", 0))
    }

    @Test
    fun capKeepsStrongest() {
        var m = emptyMap<String, UsageScore>()
        repeat(UsageRank.MAX_ENTRIES + 5) { m = UsageRank.record(m, "k$it", 0) }
        m = UsageRank.record(m, "k0", 0)
        assertEquals(UsageRank.MAX_ENTRIES, m.size)
        assertTrue("k0" in m)
    }

    @Test
    fun roundTripAndBadInput() {
        val m = UsageRank.record(emptyMap(), "x", 123)
        assertEquals(m, UsageRank.decode(UsageRank.encode(m)))
        assertTrue(UsageRank.decode("{bad").isEmpty())
        assertTrue(UsageRank.decode("""{"y":{"score":-1,"lastMs":0}}""").isEmpty())
    }

    @Test
    fun boostReordersSameKindMatchesOnly() {
        val apps = listOf(SearchableApp("a.cam", "Camera"), SearchableApp("a.cal", "Calendar"), SearchableApp("a.chrome", "Chrome"))
        // Shorter labels win ties on a prefix match.
        assertEquals("Camera", AppSearch.fuzzy(apps, "ca").first().label)
        val boosted = AppSearch.fuzzy(apps, "ca") { if (it.packageName == "a.cal") 300 else 0 }
        assertEquals("Calendar", boosted.first().label)
        // A boost never pulls in a non-match.
        assertEquals(2, AppSearch.fuzzy(apps, "ca") { 400 }.size)
    }

    @Test
    fun mostUsedRowTakesTheStrongestAppHabits() {
        val day = 86_400_000L
        val now = 100 * day
        var m = emptyMap<String, com.victorious.launch.core.search.UsageScore>()
        repeat(5) { m = UsageRank.record(m, "app:chrome", now - 1000) }
        repeat(3) { m = UsageRank.record(m, "app:maps", now - 2000) }
        repeat(3) { m = UsageRank.record(m, "app:camera", now - 500) }
        repeat(9) { m = UsageRank.record(m, "shortcut:liked", now) }
        m = UsageRank.record(m, "app:faded", now - 60 * day)
        // Shortcuts are not apps; an equal score goes to the more recent use; a faded habit drops out.
        assertEquals(listOf("chrome", "camera", "maps"), UsageRank.top(m, "app:", now, limit = 4))
        assertEquals(listOf("chrome"), UsageRank.top(m, "app:", now, limit = 1))
        assertEquals(emptyList<String>(), UsageRank.top(emptyMap(), "app:", now, limit = 4))
    }
}
