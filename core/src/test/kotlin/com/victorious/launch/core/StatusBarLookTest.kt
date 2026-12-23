package com.victorious.launch.core

import com.victorious.launch.core.launcher.HomeLayoutConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StatusBarLookTest {
    @Test
    fun offByDefaultAndStored() {
        val d = HomeLayoutConfig()
        assertFalse(d.hideStatusBar)
        assertFalse(d.darkStatusIcons)
        val c = d.copy(hideStatusBar = true, darkStatusIcons = true)
        assertEquals(c, HomeLayoutConfig.decode(c.encode()))
        // Older saved settings without the keys keep the defaults.
        assertEquals(d, HomeLayoutConfig.decode(d.encode().replace(";hideStatusBar=false;darkStatusIcons=false", "")))
    }
}
