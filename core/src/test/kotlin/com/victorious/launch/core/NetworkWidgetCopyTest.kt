package com.victorious.launch.core

import com.victorious.launch.core.status.WidgetAccent
import com.victorious.launch.network.NetworkAlert
import com.victorious.launch.network.NetworkAlertKind
import com.victorious.launch.network.NetworkRat
import com.victorious.launch.network.NetworkSample
import com.victorious.launch.network.NetworkWidgetCopy
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkWidgetCopyTest {
    private val now = 10_000_000L

    @Test
    fun offSaysSo() {
        val t = NetworkWidgetCopy.of(false, null, null, now)
        assertEquals("Monitor is off", t.line1)
        assertEquals(WidgetAccent.UNKNOWN, t.accent)
    }

    @Test
    fun healthyReadingShowsNetworkSignalAndCell() {
        val t = NetworkWidgetCopy.of(true, NetworkSample(now - 1000, NetworkRat.LTE, rsrp = -98, cellId = "311480-12"), null, now)
        assertEquals("4G LTE · -98 dBm good", t.line1)
        assertEquals("No alerts · cell 311480-12", t.line2)
        assertEquals(WidgetAccent.OK, t.accent)
    }

    @Test
    fun recent2gAlertIsRed() {
        val alert = NetworkAlert(NetworkAlertKind.UNEXPECTED_2G, now - 120_000, "x")
        val t = NetworkWidgetCopy.of(true, NetworkSample(now, NetworkRat.GSM), alert, now)
        assertEquals("2G GSM", t.line1)
        assertEquals("Unexpected 2G · 2 min ago", t.line2)
        assertEquals(WidgetAccent.DOWN, t.accent)
    }

    @Test
    fun oldReadingIsMarkedStale() {
        val t = NetworkWidgetCopy.of(true, NetworkSample(now - 3_600_000, NetworkRat.NR, rsrp = -80), null, now)
        assertEquals("Last reading 1 h ago", t.line2)
        assertEquals(WidgetAccent.STALE, t.accent)
    }
}
