package com.victorious.launch.test

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Work profile (Island) apps open on tap: the "work apps do nothing" bug.
 *
 * CI makes a managed profile with `pm create-user --profileOf 0 --managed` before the run
 * (scripts/emulator/run-device-tests.sh). VictorLaunch did not create it, which is also the case
 * of a profile made by another app such as Island. Skipped when no work profile exists.
 */
@RunWith(AndroidJUnit4::class)
class WorkProfileLaunchTest {
    private var workUser: Int = -1

    @Before
    fun setUp() {
        workUser = parseWorkUser(Device.shell("pm list users"))
        assumeTrue("No work profile on this device", workUser > 0)
        Device.makeDefaultHome()
        Device.goHome()
    }

    @Test
    fun drawerIslandTab_tapOpensTheAppInTheWorkProfile() {
        openWorkAppFromIslandTab()
        Device.goHome()
    }

    @Test
    fun drawerIslandTab_homeAfterTheWorkAppGoesHomeInOnePress() {
        val name = openWorkAppFromIslandTab()
        SystemClock.sleep(1_000)
        // Before 2026-12-24 this press brought back the open drawer and a second press was needed.
        Device.pressHomeOnceExpectHome("Home after opening work app $name from the Island tab")
        Device.assertHomeFocused("after one Home press from work app $name")
    }

    /** Opens a stock app from the drawer's Island tab, checks it runs in the work profile, returns its name. */
    private fun openWorkAppFromIslandTab(): String {
        Device.clickDesc("App drawer")
        Device.waitFor(By.text("Apps"), "the app drawer")
        val tab = Device.ui.findObject(By.text("Island"))
        assumeTrue("Drawer shows no Island tab for user $workUser", tab != null)
        tab!!.click()
        Device.ui.waitForIdle()
        SystemClock.sleep(1_000)
        Device.screenshot("drawer-island-tab")
        val app =
            listOf("Settings", "Contacts", "Files", "Clock", "Calendar", "Camera", "Chrome")
                .firstNotNullOfOrNull { Device.ui.findObject(By.text(it)) }
        assumeTrue("Island tab lists no stock app", app != null)
        val name = app!!.text
        app.click()
        val deadline = SystemClock.uptimeMillis() + 8_000
        var confirmedResume = false
        var focus = Device.focusedWindow()
        while (!focus.contains(" u$workUser ") && SystemClock.uptimeMillis() < deadline) {
            // Earlier smoke tests can leave the emulator's work profile paused.
            // Only answer our own prompt for the selected app, never a system PIN screen.
            if (!confirmedResume && Device.ui.hasObject(
                    By.pkg("com.victorious.launch").text("Turn on work apps to open $name."),
                )
            ) {
                val resume = Device.ui.findObject(By.pkg("com.victorious.launch").res("android:id/button1"))
                if (resume != null && resume.text.equals("Turn on", ignoreCase = true)) {
                    confirmedResume = true
                    TestArtifacts.note("Confirmed work profile resume for $name")
                    resume.click()
                }
            }
            SystemClock.sleep(300)
            focus = Device.focusedWindow()
        }
        Device.screenshot("island-app-opened")
        TestArtifacts.note("Island launch of $name: $focus")
        assertTrue(
            "Tapping $name in the Island tab did not open it in work profile user $workUser; focus: $focus. Log: ${Device.launchLog()}",
            focus.contains(" u$workUser "),
        )
        return name
    }

    private fun parseWorkUser(listing: String): Int =
        listing.lineSequence()
            .mapNotNull { Regex("UserInfo\\{(\\d+):([^:]*):([0-9a-fA-F]+)\\}").find(it) }
            .map { it.groupValues[1].toInt() to it.groupValues[3].toInt(16) }
            // FLAG_MANAGED_PROFILE = 0x20
            .firstOrNull { (id, flags) -> id != 0 && flags and 0x20 != 0 }
            ?.first ?: -1
}
