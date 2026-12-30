package com.victorious.launch.test

import android.graphics.Rect
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Drives VictorLaunch as the phone's Home app, the way a person does: home, drawer, search,
 * long-press menus, Settings, the setup guide, the Fleet page, widgets and the toolbar screens.
 *
 * A crash anywhere fails the run (the test process is VictorLaunch's process). The rotation test
 * also fails if old home Activities are still alive after a garbage collection.
 */
@RunWith(AndroidJUnit4::class)
class LauncherSmokeTest {
    @Before
    fun setUp() {
        Device.makeDefaultHome()
        Device.ui.setOrientationNatural()
        Device.goHome()
    }

    @Test
    fun shelfCanBeEnabledOpenedAndRemoved() {
        fun toggleShelf() {
            Device.waitFor(By.text("Personal"), "Personal Space").click()
            Device.waitFor(By.text("Edit shortcuts"), "shortcut editor").click()
            Device.waitFor(By.text("Shelf"), "Shelf switch").click()
            Device.waitFor(By.text("Apply shortcuts"), "apply shortcuts").click()
            Device.ui.waitForIdle()
        }
        toggleShelf()
        Device.waitFor(By.text("Shelf"), "Shelf button above dock").click()
        Device.waitFor(By.text("Shelf note"), "Shelf note editor")
        Device.waitFor(By.text("Cancel"), "cancel note").click()
        Device.ui.waitForIdle()
        toggleShelf()
        assertTrue("Shelf should be hidden", !Device.ui.hasObject(By.text("Shelf")))
    }

    @Test
    fun switchSpacesAndReturn() {
        Device.waitFor(By.text("Personal"), "Personal Space button").click()
        Device.waitFor(By.text("Switch to Developer"), "Developer choice").click()
        Device.waitFor(By.text("Developer"), "Developer Space button").click()
        Device.waitFor(By.text("Switch to Personal"), "Personal choice").click()
        Device.waitFor(By.text("Personal"), "restored Personal Space")
        Device.assertHomeFocused("after Space round trip")
    }

    @Test
    fun savedLayoutCanBeReviewedAndRestored() {
        Device.waitFor(By.text("Personal"), "Space picker").click()
        Device.waitFor(By.text("Save layout"), "save layout action").click()
        Device.waitFor(By.text("Save"), "confirm save").click()
        Device.ui.waitForIdle()
        Device.waitFor(By.text("Personal"), "reopen Spaces").click()
        Device.waitFor(By.text("Review saved layout"), "restore preview").click()
        Device.waitFor(By.text("Restore"), "confirm restore").click()
        Device.ui.waitForIdle()
        Device.waitFor(By.text("Personal"), "restored Space")
        Device.assertHomeFocused("after restoring Personal")
    }

    @Test
    fun home_showsAndIsNotBlank() {
        Device.assertHomeFocused("home")
        Device.assertNotBlank("home")
        Device.waitFor(By.desc("App drawer"), "the dock's App drawer button")
        Device.waitFor(By.desc("Edit home"), "the Edit home button above the dock")
    }

    @Test
    fun homeButton_whileHomeShows_staysOnHome() {
        val pid = Device.pid()
        repeat(5) {
            Device.ui.pressHome()
            Device.ui.waitForIdle()
        }
        Device.assertHomeFocused("after 5 Home presses")
        assertEquals("VictorLaunch restarted while Home was pressed", pid, Device.pid())
    }

    @Test
    fun homeButton_afterOpeningAnAppFromTheDrawer_goesHomeInOnePress() {
        openDrawer()
        val app = firstSystemApp()
        val name = app.text
        app.click()
        Device.waitForOtherAppInFront("$name, opened from the drawer")
        SystemClock.sleep(1_000)
        // Before 2026-12-24 this press brought back the open drawer and a second press was needed.
        Device.pressHomeOnceExpectHome("Home after opening $name from the drawer")
        Device.assertHomeFocused("after one Home press from $name")
    }

    @Test
    fun settings_pageOpenedFromLowOnTheHubOpensAtItsTop() {
        val density = Device.instrumentation.targetContext.resources.displayMetrics.density
        for (page in listOf("Help", "Setup & backup", "Power tools")) {
            openSettings()
            // Scroll the hub to its end so the page is opened from low down, the case that showed
            // pages part-way down before 2026-12-24.
            repeat(6) { Device.ui.findObject(By.scrollable(true))?.scroll(androidx.test.uiautomator.Direction.DOWN, 1f) }
            Device.ui.waitForIdle()
            val row = Device.ui.findObject(By.text(page)) ?: runCatching { Device.scrollTo(page) }.getOrNull()
            if (row == null) {
                TestArtifacts.note("Settings hub page not found: $page")
                continue
            }
            Device.clickOrRefind(row, By.text(page))
            Device.ui.waitForIdle()
            Device.screenshot("settings-opens-at-top-" + page.filter { it.isLetterOrDigit() })
            val back = Device.waitFor(By.desc("Back"), "the Back button at the top of Settings → $page", 3_000)
            val pageTop = Device.ui.findObject(By.scrollable(true))?.visibleBounds?.top ?: 0
            val b = back.visibleBounds
            assertTrue(
                "Settings → $page opened part-way down: its header is at y=${b.top} (height ${b.height()}), the page starts at y=$pageTop",
                b.height() > 0 && b.top <= pageTop + (96 * density).toInt(),
            )
            // Back to the hub (so Settings reopens there), then home for the next page.
            Device.clickOrRefind(back, By.desc("Back"))
            Device.ui.waitForIdle()
            Device.goHome()
        }
        Device.assertHomeFocused("after the Settings pages")
    }

    @Test
    fun drawer_opensSearchesAndLongPressMenuFitsOnScreen() {
        openDrawer()
        Device.assertNotBlank("drawer")
        val app = firstSystemApp()
        val name = app.text
        app.longClick()
        val info = Device.waitFor(By.text("App info"), "the long-press menu (App info) for $name")
        Device.screenshot("drawer-long-press")
        assertFitsAboveNavBar("long-press menu for $name", menuBottom(info))
        Device.ui.pressBack()
        Device.ui.waitForIdle()

        // Search: the field filters the list to the app typed.
        val field = Device.waitFor(By.clazz("android.widget.EditText"), "the drawer search field")
        field.text = name
        Device.ui.waitForIdle()
        Device.waitFor(By.text(name), "$name in search results")
        Device.screenshot("drawer-search")
        Device.ui.pressBack()
        Device.ui.pressBack()
        Device.goHome()
        Device.assertHomeFocused("after closing the drawer")
    }

    @Test
    fun settings_everyHubPageOpensAndScrollsToTheEnd() {
        val pages =
            listOf(
                "Look & feel", "Home screen", "Search", "Fleet", "Accounts & widgets", "Add-ons",
                "Privacy & security", "Power tools", "Setup & backup", "Help",
            )
        val pid = Device.pid()
        for (page in pages) {
            openSettings()
            // The search field can be the first scrollable node. Swipe the list area
            // directly if the accessibility scroll didn't expose the requested row.
            val ui = Device.ui
            var row = ui.findObject(By.text(page)) ?: runCatching { Device.scrollTo(page) }.getOrNull()
            if (row == null) {
                val x = ui.displayWidth / 2
                val low = ui.displayHeight * 4 / 5
                val high = ui.displayHeight * 2 / 5
                for (step in 0 until 9) {
                    if (step < 3) ui.swipe(x, high, x, low, 30) else ui.swipe(x, low, x, high, 30)
                    ui.waitForIdle()
                    row = ui.findObject(By.text(page))
                    if (row != null) break
                }
            }
            (row ?: Device.waitFor(By.text(page), "Settings hub page $page")).click()
            Device.ui.waitForIdle()
            // Every section on the page composes as it scrolls into view; a crash in any fails here.
            repeat(15) {
                Device.ui.findObject(By.scrollable(true))?.scroll(androidx.test.uiautomator.Direction.DOWN, 1f)
            }
            Device.ui.waitForIdle()
            Device.screenshot("settings-" + page.filter { it.isLetterOrDigit() })
            Device.assertHomeFocused("Settings → $page")
            Device.goHome()
        }
        assertEquals("VictorLaunch restarted while going through Settings", pid, Device.pid())
    }

    @Test
    fun setupGuide_opensFromSettingsAndCloses() {
        openSettingsPage("Setup & backup")
        Device.scrollTo("Open setup guide").click()
        Device.waitFor(By.text("Set up VictorLaunch"), "the setup guide")
        Device.assertNotBlank("setup-guide")
        Device.waitFor(By.text("Later"), "the guide's Later button")
        Device.clickAgain(By.text("Later"))
        // The guide closes with an animation; let Home settle before pressing Home.
        Device.ui.waitForIdle()
        Device.goHome()
        Device.assertHomeFocused("after closing the setup guide")
    }

    @Test
    fun widgetPage_opensFromHomeSwipe() {
        // The widget page is left of the first home page and starts empty.
        val ui = Device.ui
        ui.swipe(ui.displayWidth / 6, ui.displayHeight / 2, ui.displayWidth * 5 / 6, ui.displayHeight / 2, 15)
        ui.waitForIdle()
        Device.waitFor(By.text("Add any widget"), "Add any widget on the widget page")
        Device.assertNotBlank("widget-page")
        Device.waitFor(By.desc("Back to home"), "the Home button on the widget page").click()
        Device.assertHomeFocused("after leaving the widget page")
    }

    @Test
    fun fleetPage_opensFromHomeButton() {
        // The Fleet dashboard opens from the Fleet apps button above the dock, not from a swipe.
        Device.waitFor(By.desc("Fleet apps"), "the Fleet apps button above the dock").click()
        Device.ui.waitForIdle()
        Device.waitFor(By.text("Fleet"), "the Fleet page title")
        Device.assertNotBlank("fleet-page")
        Device.waitFor(By.text("Back to home"), "Back to home on the Fleet page").click()
        Device.assertHomeFocused("after leaving the Fleet page")
    }

    @Test
    fun fleetInstallScreen_opensFromSettings() {
        openSettingsPage("Fleet")
        Device.scrollTo("Install / Update fleet apps").click()
        SystemClock.sleep(3_000) // reads the public fleet feed
        Device.screenshot("fleet-install")
        Device.assertHomeFocused("Install / Update screen")
        Device.goHome()
    }

    @Test
    fun widgets_pickerOpensAndAddsDeviceInfo() {
        Device.clickDesc("Edit home")
        Device.waitFor(By.text("Add widget"), "Add widget in the Edit home menu").click()
        Device.waitFor(By.text("Widgets"), "the widget picker")
        Device.screenshot("widget-picker")
        val deviceInfo = Device.ui.findObject(By.text("Device info"))
        if (deviceInfo != null) {
            deviceInfo.click()
            Device.ui.waitForIdle()
            // Android's one-time "allow widgets" sheet, in case grantbind did not stick.
            Device.ui.findObject(By.text("Create"))?.click()
            SystemClock.sleep(1_500)
        } else {
            Device.clickText("Close")
            TestArtifacts.note("Widget picker had no Device info row")
        }
        Device.goHome()
        Device.assertHomeFocused("after adding a widget")
        Device.assertNotBlank("home-with-widget")
    }

    @Test
    fun toolbarScreens_openAndCloseWithoutCrashing() {
        val pid = Device.pid()
        // Network Monitor and Island sit on the bar; the rest are in its More menu.
        val inMore = setOf("Help", "Mods", "My modules", "Developer panel")
        for (label in listOf("Help", "Mods", "My modules", "Network Monitor", "Developer panel", "Island")) {
            if (label in inMore) {
                Device.clickDesc("More")
                if (!Device.has(By.text(label), 2_000)) {
                    TestArtifacts.note("More menu item not shown: $label")
                    Device.ui.pressBack()
                    continue
                }
                Device.clickText(label)
            } else {
                if (!Device.has(By.desc(label), 2_000)) {
                    TestArtifacts.note("Toolbar button not shown: $label")
                    continue
                }
                Device.clickDesc(label)
            }
            SystemClock.sleep(1_500)
            Device.screenshot("screen-" + label.filter { it.isLetterOrDigit() })
            Device.assertHomeFocused("$label screen")
            Device.ui.pressBack()
            Device.goHome()
        }
        assertEquals("VictorLaunch restarted while opening toolbar screens", pid, Device.pid())
    }

    @Test
    fun rotation_homeAndDrawerSurvive() {
        val ui = Device.ui
        ui.setOrientationLeft()
        SystemClock.sleep(1_000)
        Device.assertHomeFocused("home, landscape")
        Device.assertNotBlank("home-landscape")
        openDrawer()
        ui.setOrientationNatural()
        SystemClock.sleep(1_000)
        Device.assertHomeFocused("drawer, back to portrait")
        ui.pressBack()
        Device.goHome()
        // Each rotation makes a new HomeActivity; the old ones must be freed.
        repeat(4) {
            ui.setOrientationLeft()
            SystemClock.sleep(800)
            ui.setOrientationNatural()
            SystemClock.sleep(800)
        }
        Device.goHome()
        val activities = Device.activityCount()
        TestArtifacts.note("Activities alive after 9 rotations: $activities")
        assertTrue("$activities VictorLaunch Activities alive after rotating; old home screens leaked", activities in 0..2)
    }

    @Test
    fun screenOffAndOn_homeComesBack() {
        val ui = Device.ui
        val pid = Device.pid()
        ui.sleep()
        SystemClock.sleep(3_000)
        ui.wakeUp()
        Device.shell("wm dismiss-keyguard")
        SystemClock.sleep(1_500)
        Device.goHome()
        Device.assertHomeFocused("after screen off and on")
        Device.assertNotBlank("home-after-wake")
        assertEquals("VictorLaunch restarted over a screen off", pid, Device.pid())
    }

    /** Opens the Settings hub with an empty search, whatever an earlier test left in the field. */
    private fun openSettings() {
        Device.clickDesc("Settings")
        val hub = By.text("VictorLaunch · Victorious Framework")
        // Settings reopens on the page last shown; step back to the hub.
        repeat(2) {
            if (!Device.has(hub, 2_000)) Device.ui.findObject(By.desc("Back"))?.click()
        }
        Device.waitFor(hub, "the Settings hub header")
        Device.ui.findObject(By.clazz("android.widget.EditText"))?.let { field ->
            if (!field.text.isNullOrEmpty() && field.text != "Search settings") {
                field.clear()
                Device.ui.waitForIdle()
            }
        }
    }

    private fun openSettingsPage(title: String) {
        openSettings()
        val row = Device.ui.findObject(By.text(title)) ?: Device.scrollTo(title)
        row.click()
        Device.ui.waitForIdle()
    }

    private fun openDrawer() {
        Device.clickDesc("App drawer")
        Device.waitFor(By.text("Apps"), "the app drawer")
    }

    /** First stock app found in the drawer, so the test needs nothing installed. */
    private fun firstSystemApp(): UiObject2 {
        for (name in listOf("Clock", "Contacts", "Files", "Camera", "Phone", "Calendar", "Chrome", "Messages")) {
            Device.ui.findObject(By.text(name))?.let { return it }
        }
        return Device.scrollTo("Settings")
    }

    /** Lowest edge of the popup that holds [item]: climbs to the outermost parent in its window. */
    private fun menuBottom(item: UiObject2): Int {
        var node: UiObject2 = item
        var bottom = item.visibleBounds.bottom
        while (true) {
            val parent = node.parent ?: break
            val b: Rect = parent.visibleBounds
            // Stop at the full-screen root of the popup window.
            if (b.height() >= Device.ui.displayHeight - 4) break
            bottom = maxOf(bottom, b.bottom)
            node = parent
        }
        return bottom
    }

    private fun assertFitsAboveNavBar(
        what: String,
        bottom: Int,
    ) {
        val limit = Device.ui.displayHeight - Device.navBarHeight()
        assertTrue("$what ends at y=$bottom, below the navigation bar top y=$limit", bottom <= limit)
    }
}
