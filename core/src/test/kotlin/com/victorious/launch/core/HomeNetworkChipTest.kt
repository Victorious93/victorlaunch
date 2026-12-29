package com.victorious.launch.core

import com.victorious.launch.core.status.HomeLink
import com.victorious.launch.core.status.HomeLinkTone
import com.victorious.launch.core.status.HomeNetworkChip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeNetworkChipTest {
    @Test
    fun wifiInAirplaneModeReadsWifi() {
        // Airplane mode on, Wi-Fi connected and working.
        val chip = HomeNetworkChip.of(HomeLink(connected = true, wifi = true, validated = true))
        assertEquals("Network Wi-Fi", chip.text)
        assertEquals(HomeLinkTone.GOOD, chip.tone)
    }

    @Test
    fun transports() {
        assertEquals("Network Mobile", HomeNetworkChip.of(HomeLink(connected = true, cellular = true, validated = true)).text)
        assertEquals("Network Ethernet", HomeNetworkChip.of(HomeLink(connected = true, ethernet = true, validated = true)).text)
        assertEquals("Network VPN", HomeNetworkChip.of(HomeLink(connected = true, vpn = true, validated = true)).text)
        assertEquals("Network Wi-Fi + VPN", HomeNetworkChip.of(HomeLink(connected = true, wifi = true, vpn = true, validated = true)).text)
        assertEquals("Network Connected", HomeNetworkChip.of(HomeLink(connected = true, other = true, validated = true)).text)
    }

    @Test
    fun offlineAndUnvalidated() {
        assertEquals("Network offline", HomeNetworkChip.of(HomeLink(connected = false)).text)
        val captive = HomeNetworkChip.of(HomeLink(connected = true, wifi = true, validated = false))
        assertEquals("Network Wi-Fi · no internet", captive.text)
        assertEquals(HomeLinkTone.WARN, captive.tone)
        assertEquals("Network checking…", HomeNetworkChip.of(null).text)
    }

    @Test
    fun neverSaysNoData() {
        val links =
            listOf(
                null,
                HomeLink(connected = false),
                HomeLink(connected = true),
                HomeLink(connected = true, wifi = true),
                HomeLink(connected = true, cellular = true, validated = true),
            )
        links.forEach { assertFalse(HomeNetworkChip.of(it).text.contains("no data")) }
    }
}
