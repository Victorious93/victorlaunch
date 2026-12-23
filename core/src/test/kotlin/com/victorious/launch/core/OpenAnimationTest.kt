package com.victorious.launch.core

import com.victorious.launch.core.launcher.HomeLayoutConfig
import com.victorious.launch.core.launcher.OpenAnimation
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenAnimationTest {
    @Test
    fun systemByDefaultAndForUnknownNames() {
        assertEquals(OpenAnimation.SYSTEM, HomeLayoutConfig().openAnimation)
        assertEquals(OpenAnimation.SYSTEM, OpenAnimation.fromName(null))
        assertEquals(OpenAnimation.SYSTEM, OpenAnimation.fromName("SPIN"))
        assertEquals(OpenAnimation.SYSTEM, HomeLayoutConfig.decode("dockIcons=5").openAnimation)
    }

    @Test
    fun everyChoiceIsStored() {
        OpenAnimation.entries.forEach { a ->
            val c = HomeLayoutConfig(openAnimation = a)
            assertEquals(a, HomeLayoutConfig.decode(c.encode()).openAnimation)
        }
    }
}
