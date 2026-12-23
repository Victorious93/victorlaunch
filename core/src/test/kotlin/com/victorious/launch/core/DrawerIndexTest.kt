package com.victorious.launch.core

import com.victorious.launch.core.launcher.DrawerIndex
import com.victorious.launch.core.launcher.HomeLayoutConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DrawerIndexTest {
    @Test
    fun lettersStartWhereTheirFirstAppIs() {
        val labels = listOf("2FA", "Átomo", "Calendar", "Camera", "Éclair", "maps", "ящик")
        assertEquals(
            listOf('#' to 0, 'A' to 1, 'C' to 2, 'E' to 4, 'M' to 5),
            DrawerIndex.letters(labels),
        )
    }

    @Test
    fun fingerPositionPicksALetter() {
        val l = listOf('A' to 0, 'B' to 3, 'C' to 9, 'D' to 12)
        assertEquals('A', DrawerIndex.at(0f, l)!!.first)
        assertEquals('B', DrawerIndex.at(0.3f, l)!!.first)
        assertEquals('D', DrawerIndex.at(1f, l)!!.first)
        assertEquals('A', DrawerIndex.at(-2f, l)!!.first)
        assertNull(DrawerIndex.at(0.5f, emptyList()))
    }

    @Test
    fun drawerSwitchesDefaultAndSurviveEncoding() {
        val d = HomeLayoutConfig()
        assertEquals(true, d.drawerFastScroll)
        assertFalse(d.drawerRememberPosition)
        assertFalse(d.drawerCloseAfterLaunch)
        val c = d.copy(drawerFastScroll = false, drawerRememberPosition = true, drawerCloseAfterLaunch = true)
        assertEquals(c, HomeLayoutConfig.decode(c.encode()))
    }
}
