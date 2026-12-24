package com.victorious.launch.core

import com.victorious.launch.network.NetworkRat
import com.victorious.launch.network.NetworkSample
import com.victorious.launch.network.NetworkTile
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkTileTest {
    @Test
    fun tapTurnsOffOrOnOrOpensTheScreenForPermissions() {
        assertEquals(NetworkTile.Tap.TURN_OFF, NetworkTile.onTap(true, false, false))
        assertEquals(NetworkTile.Tap.TURN_ON, NetworkTile.onTap(false, true, true))
        assertEquals(NetworkTile.Tap.OPEN_SCREEN, NetworkTile.onTap(false, true, false))
        assertEquals(NetworkTile.Tap.OPEN_SCREEN, NetworkTile.onTap(false, false, true))
    }

    @Test
    fun subtitleShowsStateOrNetwork() {
        assertEquals("Off", NetworkTile.subtitle(false, null))
        assertEquals("Waiting", NetworkTile.subtitle(true, null))
        assertEquals("5G SA", NetworkTile.subtitle(true, NetworkSample(0, NetworkRat.NR)))
    }
}
