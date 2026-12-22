package com.victorious.launch.core

import com.victorious.launch.core.launcher.LockdownList
import com.victorious.launch.core.launcher.SearchableApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockdownListTest {
    private val apps =
        listOf(
            SearchableApp("com.android.chrome", "Chrome"),
            SearchableApp("org.telegram.messenger", "Telegram"),
            SearchableApp("com.spotify.music", "Spotify"),
            SearchableApp("com.whatsapp", "WhatsApp"),
        )

    @Test
    fun hiddenAndLockedAppsComeFirst() {
        val rows = LockdownList.rows(apps, hidden = setOf("com.whatsapp"), locked = setOf("org.telegram.messenger"), query = "")
        assertEquals(listOf("Telegram", "WhatsApp", "Chrome", "Spotify"), rows.map { it.label })
        assertTrue(rows[0].locked)
        assertTrue(rows[1].hidden)
    }

    @Test
    fun appsThatNoLongerLaunchStayListedSoTheyCanComeBack() {
        val rows = LockdownList.rows(apps, hidden = setOf("com.example.disabled"), locked = emptySet(), query = "")
        val gone = rows.first()
        assertEquals("com.example.disabled", gone.packageName)
        assertTrue(gone.missing && gone.hidden)
    }

    @Test
    fun searchFiltersByLabelOrPackage() {
        assertEquals(listOf("Spotify"), LockdownList.rows(apps, emptySet(), emptySet(), "spot").map { it.label })
        assertEquals(listOf("Telegram"), LockdownList.rows(apps, emptySet(), emptySet(), "telegram").map { it.label })
        assertEquals(listOf("com.example.disabled"), LockdownList.rows(apps, setOf("com.example.disabled"), emptySet(), "example").map { it.label })
    }

    @Test
    fun limitAndToggle() {
        assertEquals(2, LockdownList.rows(apps, emptySet(), emptySet(), "", limit = 2).size)
        assertEquals(setOf("a"), LockdownList.toggle(emptySet(), "a"))
        assertEquals(emptySet<String>(), LockdownList.toggle(setOf("a"), "a"))
    }
}
