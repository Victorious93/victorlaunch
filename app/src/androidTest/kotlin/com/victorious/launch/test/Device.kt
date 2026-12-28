package com.victorious.launch.test

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import java.io.File

/** Shared steps for the device tests: drive the phone the way a person does, through UiAutomator. */
object Device {
    const val PKG = "com.victorious.launch"
    const val HOME = "$PKG/.launcher.HomeActivity"
    private const val WAIT = 10_000L

    val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    val ui: UiDevice get() = UiDevice.getInstance(instrumentation)

    /** Runs a shell command as the shell user and returns its output. */
    fun shell(command: String): String = ui.executeShellCommand(command)

    /** Makes VictorLaunch the default Home app, as a person would in Settings → Default apps. */
    fun makeDefaultHome() {
        shell("cmd package set-home-activity $HOME")
        // Lets the widget picker bind widgets without the one-time Android dialog.
        shell("appwidget grantbind --package $PKG --user 0")
    }

    /** Presses Home and waits for the home screen, skipping the first-run guide if it opens. */
    fun goHome(): Boolean {
        // Let whatever screen is closing settle before pressing Home: a press while a screen is
        // still animating away can land while the window is being replaced.
        ui.waitForIdle()
        var sawSetup = false
        var presses = 0
        while (presses < 3) {
            ui.pressHome()
            ui.waitForIdle()
            presses++
            if (ui.wait(Until.hasObject(By.text("Set up VictorLaunch")), if (presses == 1) 3_000 else 500) == true) {
                sawSetup = true
                TestArtifacts.note("First-run setup guide opened by itself")
                // The guide closes itself after the tap, so the button can go stale mid-click.
                if (!clickText("Skip setup")) clickText("Later")
                ui.waitForIdle()
            }
            // A Home press while another app is in front brings VictorLaunch back and closes the app
            // drawer; a screen such as Settings closes on the next press.
            if (homeShowing()) break
        }
        if (presses > 1) TestArtifacts.note("Home needed $presses presses to show the home screen (window: " + focusedWindow() + ")")
        waitFor(By.desc("Settings"), "the home screen toolbar (Settings button)")
        return sawSetup
    }

    /** True when the home screen toolbar is on screen and VictorLaunch has focus. */
    private fun homeShowing(): Boolean {
        if (!has(By.desc("Settings"), 3_000)) return false
        val deadline = SystemClock.uptimeMillis() + 3_000
        while (!focusedWindow().contains(PKG) && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(250)
        }
        return focusedWindow().contains(PKG)
    }

    /**
     * Presses Home once and fails unless the home screen shows. Use it after opening another app:
     * one press must bring home back with the drawer closed, not the drawer that opened the app.
     */
    fun pressHomeOnceExpectHome(context: String) {
        ui.pressHome()
        ui.waitForIdle()
        val home = has(By.desc("Settings"), 5_000) && has(By.desc("Add widget"), 1_000)
        if (!home) {
            screenshot("one-home-press-" + context.filter { it.isLetterOrDigit() }.take(40))
            fail("$context: one Home press did not show the home screen. Window: ${focusedWindow()}. On screen: ${visibleTexts()}")
        }
    }

    /** Waits until an app other than VictorLaunch has focus, then returns that window line. */
    fun waitForOtherAppInFront(what: String): String {
        val deadline = SystemClock.uptimeMillis() + WAIT
        var focus = focusedWindow()
        while ((focus.isBlank() || focus.contains(PKG)) && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(300)
            focus = focusedWindow()
        }
        if (focus.isBlank() || focus.contains(PKG)) {
            screenshot("not-opened-" + what.filter { it.isLetterOrDigit() }.take(40))
            fail("$what did not come to the front; window: $focus. On screen: ${visibleTexts()}. Log: ${launchLog()}")
        }
        return focus
    }

    fun waitFor(
        selector: BySelector,
        what: String,
        timeoutMs: Long = WAIT,
    ): UiObject2 {
        val obj = ui.wait(Until.findObject(selector), timeoutMs)
        if (obj == null) {
            screenshot("missing-" + what.filter { it.isLetterOrDigit() }.take(40))
            fail("Timed out waiting for $what. Window: ${focusedWindow()}. On screen: ${visibleTexts()}")
        }
        return obj!!
    }

    /** Text and content descriptions on screen, for failure messages. */
    fun visibleTexts(): String =
        runCatching {
            val nodes = ui.findObjects(By.text(java.util.regex.Pattern.compile(".+"))) + ui.findObjects(By.desc(java.util.regex.Pattern.compile(".+")))
            nodes.mapNotNull { it.text ?: it.contentDescription }.distinct().take(40).joinToString(" | ") { it.take(40) }
        }.getOrDefault("(could not read)")

    fun has(
        selector: BySelector,
        timeoutMs: Long = 3_000,
    ): Boolean = ui.wait(Until.hasObject(selector), timeoutMs) == true

    /**
     * Clicks the object matching [selector], finding it again on every try. UiAutomator throws
     * StaleObjectException when the node it found is replaced before the click lands (for example
     * the setup guide closing), so a stale click re-finds the object instead of failing the test.
     * Returns false when nothing matches.
     */
    fun clickAgain(
        selector: BySelector,
        tries: Int = 4,
    ): Boolean {
        repeat(tries) { attempt ->
            val obj = ui.findObject(selector)
            if (obj == null) {
                // Gone after an earlier click landed: treat that as done.
                return attempt > 0
            }
            try {
                obj.click()
                ui.waitForIdle()
                return true
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                TestArtifacts.note("Stale object on click (try " + (attempt + 1) + "), finding it again")
                SystemClock.sleep(300)
                ui.waitForIdle()
            }
        }
        return false
    }

    /** Clicks [obj], and if it went stale, finds it again with [selector] and clicks that. */
    fun clickOrRefind(
        obj: UiObject2?,
        selector: BySelector,
    ): Boolean {
        if (obj != null) {
            try {
                obj.click()
                ui.waitForIdle()
                return true
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                TestArtifacts.note("Stale object on click, finding it again")
                SystemClock.sleep(300)
            }
        }
        return clickAgain(selector)
    }

    fun clickText(text: String): Boolean = clickAgain(By.text(text))

    fun clickDesc(desc: String) {
        waitFor(By.desc(desc), "\"$desc\" button")
        if (!clickAgain(By.desc(desc))) waitFor(By.desc(desc), "\"$desc\" button").click()
        ui.waitForIdle()
    }

    /**
     * Scrolls the first scrollable container down, then up, until [text] shows, then returns it.
     * (Scrolls up too, for a screen that an earlier step left part-way down.)
     */
    fun scrollTo(
        text: String,
        maxSwipes: Int = 25,
    ): UiObject2 {
        val tried = mutableListOf<String>()
        for (direction in listOf(androidx.test.uiautomator.Direction.DOWN, androidx.test.uiautomator.Direction.UP)) {
            for (i in 0 until maxSwipes) {
                ui.findObject(By.text(text))?.let { return it }
                val area = ui.findObject(By.scrollable(true))
                val moved =
                    if (area != null) {
                        val before = shownTexts()
                        runCatching { area.scroll(direction, 0.8f) }
                        // Go by what's on screen, not scroll()'s answer: it reports "at the end"
                        // whenever it saw no scroll event, even after the list moved.
                        var ok = shownTexts() != before
                        if (!ok) {
                            // Nothing moved: the emulator may have dropped a fast swipe. Try once more,
                            // slowly, and count it as moved only if what's on screen changed.
                            val b = runCatching { area.visibleBounds }.getOrNull()
                            if (b != null) {
                                val down = direction == androidx.test.uiautomator.Direction.DOWN
                                val from = if (down) b.bottom - b.height() / 6 else b.top + b.height() / 6
                                val to = if (down) b.top + b.height() / 6 else b.bottom - b.height() / 6
                                ui.swipe(b.centerX(), from, b.centerX(), to, 80)
                                ui.waitForIdle()
                                ok = shownTexts() != before
                            }
                        }
                        if (tried.size < 6) tried += "$direction=$ok, now shows ${shownTexts().takeLast(3)}"
                        ok
                    } else {
                        val (from, to) = if (direction == androidx.test.uiautomator.Direction.DOWN) 3 to 1 else 1 to 3
                        ui.swipe(ui.displayWidth / 2, ui.displayHeight * from / 4, ui.displayWidth / 2, ui.displayHeight * to / 4, 20)
                        true
                    }
                ui.waitForIdle()
                if (!moved) break
            }
            ui.findObject(By.text(text))?.let { return it }
        }
        return waitFor(By.text(text), "\"$text\" after scrolling both ways (scrolls: $tried)", 2_000)
    }

    /** The last lines VictorLaunch and Android logged about starting activities, for failure messages. */
    fun launchLog(): String =
        runCatching {
            shell("logcat -d -t 400 -s VictorLaunch/Launch:V ActivityTaskManager:I")
                .lineSequence()
                .filter { it.contains("VictorLaunch/Launch") || it.contains("START u") || it.contains("Abort") || it.contains("Background activity") }
                .toList()
                .takeLast(8)
                .joinToString(" || ") { it.trim().take(220) }
        }.getOrDefault("(could not read logcat)")

    /** The texts on screen now, for telling whether a scroll moved anything. */
    private fun shownTexts(): List<String> =
        runCatching {
            ui.findObjects(By.text(java.util.regex.Pattern.compile(".+"))).mapNotNull { o -> runCatching { o.text }.getOrNull() }
        }.getOrDefault(emptyList())

    fun focusedWindow(): String =
        shell("dumpsys window").lineSequence().firstOrNull { it.contains("mCurrentFocus") }?.trim().orEmpty()

    fun pid(): String = shell("pidof $PKG").trim()

    /** Asserts VictorLaunch is on screen and has focus (not crashed, not covered by an error dialog). */
    fun assertHomeFocused(context: String) {
        val deadline = SystemClock.uptimeMillis() + WAIT
        var focus = focusedWindow()
        while (!focus.contains(PKG) && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(250)
            focus = focusedWindow()
        }
        if (!focus.contains(PKG)) screenshot("not-focused-" + context.filter { it.isLetterOrDigit() })
        assertTrue("$context: VictorLaunch should have focus, window was: $focus", focus.contains(PKG))
    }

    /** Saves a screenshot to test-artifacts and returns it, or null if the device refused. */
    fun screenshot(name: String): Bitmap? {
        val bmp = instrumentation.uiAutomation.takeScreenshot() ?: return null
        TestArtifacts.file("$name.png")?.let { f ->
            runCatching { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        }
        return bmp
    }

    /**
     * Fails when the screen is (nearly) one flat colour, the way a blacked-out phone looks.
     * Samples a grid of pixels and needs a few distinct colours and some non-black pixels.
     */
    fun assertNotBlank(name: String) {
        ui.waitForIdle()
        val bmp = screenshot(name) ?: return
        val colours = HashSet<Int>()
        var bright = 0
        var total = 0
        val step = 24
        var y = step / 2
        while (y < bmp.height) {
            var x = step / 2
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                colours += c and 0xF0F0F0
                if (Color.red(c) + Color.green(c) + Color.blue(c) > 60) bright++
                total++
                x += step
            }
            y += step
        }
        assertTrue("$name looks blank: ${colours.size} colours, $bright of $total pixels lit", colours.size >= 8 && bright * 100 >= total)
    }

    /** Height of the system navigation bar, or 0 if Android reports none. */
    fun navBarHeight(): Int {
        val res = Resources.getSystem()
        val id = res.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (id > 0) res.getDimensionPixelSize(id) else 0
    }

    fun screenRect(): Rect = Rect(0, 0, ui.displayWidth, ui.displayHeight)

    fun saveText(
        name: String,
        text: String,
    ) {
        runCatching { TestArtifacts.file(name)?.writeText(text) }
    }

    fun artifactsDir(): File? = TestArtifacts.dir

    /**
     * Live Activity objects in VictorLaunch's process after a forced garbage collection, from the
     * "Objects" block of `dumpsys meminfo`. More than the Activities on screen means one leaked.
     */
    fun activityCount(): Int {
        repeat(3) {
            Runtime.getRuntime().gc()
            System.runFinalization()
            SystemClock.sleep(300)
        }
        val meminfo = shell("dumpsys meminfo $PKG")
        saveText("meminfo-activities.txt", meminfo)
        return Regex("Activities:\\s+(\\d+)").find(meminfo)?.groupValues?.get(1)?.toInt() ?: -1
    }
}
