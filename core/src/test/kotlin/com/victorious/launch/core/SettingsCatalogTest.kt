package com.victorious.launch.core

import com.victorious.launch.core.search.SettingsCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCatalogTest {
    private fun first(q: String, sdk: Int = 35) = SettingsCatalog.search(q, sdk).firstOrNull()?.title

    @Test
    fun commonWords() {
        assertEquals("Wi-Fi", first("wifi"))
        assertEquals("Bluetooth", first("blue"))
        assertEquals("Do Not Disturb", first("dnd"))
        assertEquals("Developer options", first("dev"))
        assertEquals("Network and internet", first("hotspot"))
        assertEquals("Airplane mode", first("airplane"))
    }

    @Test
    fun sdkAndAvailability() {
        assertTrue(SettingsCatalog.search("night light", sdk = 25).none { it.title == "Night Light" })
        assertEquals("Night Light", first("night light", sdk = 26))
        val noWifi = SettingsCatalog.search("wifi", sdk = 35, available = { !it.endsWith("WIFI_SETTINGS") })
        assertTrue(noWifi.none { it.title == "Wi-Fi" })
    }

    @Test
    fun shortOrUnknownQueries() {
        assertTrue(SettingsCatalog.search("w", sdk = 35).isEmpty())
        assertTrue(SettingsCatalog.search("spotify", sdk = 35).isEmpty())
        assertTrue(SettingsCatalog.search("battery", sdk = 35, limit = 1).size == 1)
    }

    @Test
    fun actionsAreUnique() {
        assertEquals(SettingsCatalog.PAGES.size, SettingsCatalog.PAGES.map { it.action }.toSet().size)
    }
}
