package com.victorious.launch.core

import com.victorious.launch.core.launcher.LockedLaunch
import org.junit.Assert.assertEquals
import org.junit.Test

class LockedLaunchTest {
    @Test
    fun lockedAppsNeverOpenWithoutTheBiometricPrompt() {
        assertEquals(LockedLaunch.OPEN, LockedLaunch.decide(locked = false, homeInFront = true))
        assertEquals(LockedLaunch.OPEN, LockedLaunch.decide(locked = false, homeInFront = false))
        assertEquals(LockedLaunch.ASK, LockedLaunch.decide(locked = true, homeInFront = true))
        assertEquals(LockedLaunch.REFUSE, LockedLaunch.decide(locked = true, homeInFront = false))
    }
}
