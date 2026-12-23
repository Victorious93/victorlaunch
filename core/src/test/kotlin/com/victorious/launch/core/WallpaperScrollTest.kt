package com.victorious.launch.core

import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.core.launcher.WallpaperScroll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WallpaperScrollTest {
    @Test
    fun followsThePagesWhenOn() {
        assertEquals(0f, WallpaperScroll.offset(true, 0f, 5), 0.0001f)
        assertEquals(0.25f, WallpaperScroll.offset(true, 1f, 5), 0.0001f)
        assertEquals(0.375f, WallpaperScroll.offset(true, 1.5f, 5), 0.0001f)
        assertEquals(1f, WallpaperScroll.offset(true, 4f, 5), 0.0001f)
        assertEquals(1f, WallpaperScroll.offset(true, 9f, 5), 0.0001f)
        assertEquals(0.25f, WallpaperScroll.step(true, 5), 0.0001f)
    }

    @Test
    fun staysCentredWhenOffOrOnePage() {
        assertEquals(0.5f, WallpaperScroll.offset(false, 3f, 5), 0.0001f)
        assertEquals(0.5f, WallpaperScroll.offset(true, 0f, 1), 0.0001f)
        assertEquals(0f, WallpaperScroll.step(false, 5), 0.0001f)
    }

    @Test
    fun offByDefaultAndStored() {
        assertFalse(HomeLayoutConfig().wallpaperScroll)
        val c = HomeLayoutConfig(wallpaperScroll = true)
        assertEquals(c, HomeLayoutConfig.decode(c.encode()))
    }
}
