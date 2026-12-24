package com.victorious.launch.core

import com.victorious.launch.core.launcher.WorkLaunch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkLaunchTest {
    @Test
    fun personalAppsAlwaysOpen() {
        assertEquals(WorkLaunch.Before.OPEN, WorkLaunch.before(isWorkProfile = false, profileExists = false, quietMode = true))
    }

    @Test
    fun pausedWorkProfileAsksToTurnOn() {
        assertEquals(WorkLaunch.Before.ASK_TURN_ON, WorkLaunch.before(isWorkProfile = true, profileExists = true, quietMode = true))
        assertEquals(WorkLaunch.Before.OPEN, WorkLaunch.before(isWorkProfile = true, profileExists = true, quietMode = false))
    }

    @Test
    fun removedProfileIsReported() {
        assertEquals(WorkLaunch.Before.PROFILE_GONE, WorkLaunch.before(isWorkProfile = true, profileExists = false, quietMode = false))
    }

    @Test
    fun launchCountsAsIgnoredOnlyWhenHomeKeepsFocus() {
        assertTrue(WorkLaunch.looksIgnored(homeResumed = true, homeHasFocus = true))
        assertFalse(WorkLaunch.looksIgnored(homeResumed = false, homeHasFocus = false))
        // A lock prompt or the work challenge takes focus while home is still resumed.
        assertFalse(WorkLaunch.looksIgnored(homeResumed = true, homeHasFocus = false))
    }

    @Test
    fun amStartTargetsTheWorkUser() {
        val argv = WorkLaunch.amStartArgv("com.android.vending/.AssetBrowserActivity", 10)!!
        assertEquals(listOf("am", "start", "--user", "10"), argv.take(4))
        assertEquals("com.android.vending/.AssetBrowserActivity", argv.last())
        assertTrue(argv.contains("android.intent.category.LAUNCHER"))
    }

    @Test
    fun amStartRefusesOddInput() {
        assertNull(WorkLaunch.amStartArgv("com.foo/.Main; reboot", 10))
        assertNull(WorkLaunch.amStartArgv("--user 0 com.foo/.Main", 10))
        assertNull(WorkLaunch.amStartArgv("com.foo/.Main", -1))
        assertTrue(WorkLaunch.isValidComponent("org.telegram.messenger/org.telegram.ui.LaunchActivity"))
        assertTrue(WorkLaunch.isValidComponent("com.foo_bar.app/.Main\$Inner"))
    }

    @Test
    fun amStartOutputIsRead() {
        assertFalse(WorkLaunch.amStartFailed("Starting: Intent { act=android.intent.action.MAIN }"))
        assertFalse(
            WorkLaunch.amStartFailed(
                "Starting: Intent { }\nWarning: Activity not started, its current task has been brought to the front",
            ),
        )
        assertTrue(WorkLaunch.amStartFailed("Starting: Intent { }\nError: Activity class {com.foo/.Main} does not exist."))
        assertTrue(WorkLaunch.amStartFailed("java.lang.SecurityException: Permission Denial"))
        assertTrue(WorkLaunch.amStartFailed("error 255: no"))
    }

    @Test
    fun failureMessagesNameTheProfileAndReason() {
        assertEquals(
            "Couldn't open Chrome in the work profile: Android blocked it.",
            WorkLaunch.failureMessage("Chrome", isWorkProfile = true, error = SecurityException("x")),
        )
        assertEquals(
            "Couldn't open Chrome: the profile is off or locked.",
            WorkLaunch.failureMessage("Chrome", isWorkProfile = false, error = IllegalStateException("x")),
        )
    }
}
