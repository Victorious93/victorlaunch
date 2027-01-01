package com.victorious.launch.core

import com.victorious.launch.core.launcher.WidgetPageEntry
import com.victorious.launch.core.launcher.WidgetPageLayout
import com.victorious.launch.core.launcher.WidgetSuggestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPageTest {
    @Test
    fun storesAndReadsBack() {
        val list = listOf(WidgetPageEntry(5, 2), WidgetPageEntry(9, 4))
        assertEquals(list, WidgetPageLayout.decode(WidgetPageLayout.encode(list)))
        assertEquals(emptyList<WidgetPageEntry>(), WidgetPageLayout.decode(null))
        assertEquals(
            listOf(WidgetPageEntry(5, 6), WidgetPageEntry(7, 2)),
            WidgetPageLayout.decode("5:99,x,5:1,7,-3:2,0:2"),
        )
    }

    @Test
    fun addsMovesResizesAndRemoves() {
        var l = WidgetPageLayout.add(emptyList(), 3)
        l = WidgetPageLayout.add(l, 4, rows = 3)
        assertEquals(l, WidgetPageLayout.add(l, 3))
        assertEquals(listOf(4, 3), WidgetPageLayout.ids(WidgetPageLayout.move(l, 4, -1)))
        assertEquals(l, WidgetPageLayout.move(l, 3, -1))
        assertEquals(l, WidgetPageLayout.move(l, 4, +1))
        assertEquals(1, WidgetPageLayout.resize(WidgetPageLayout.resize(l, 3, -1), 3, -1).first().rows)
        assertEquals(6, (1..9).fold(l) { acc, _ -> WidgetPageLayout.resize(acc, 4, +1) }.last().rows)
        assertEquals(listOf(4), WidgetPageLayout.ids(WidgetPageLayout.remove(l, 3)))
    }

    @Test
    fun capsThePage() {
        val full = (1..WidgetPageLayout.MAX_WIDGETS).fold(emptyList<WidgetPageEntry>()) { acc, i -> WidgetPageLayout.add(acc, i) }
        assertFalse(WidgetPageLayout.canAdd(full))
        assertEquals(full, WidgetPageLayout.add(full, 999))
    }

    @Test
    fun offersOnlyInstalledWidgetsNotOnThePage() {
        val self = "com.victorious.launch.debug"
        val installed =
            setOf(
                self to "com.victorious.launch.widgets.SecurityWidget",
                self to "com.victorious.launch.widgets.DroidCommandWidget",
                WidgetSuggestions.PYRA_CLAW to "com.victorious.pyraclaw.widget.HubWidgetProvider",
            )
        val onPage = setOf(self to "com.victorious.launch.widgets.DroidCommandWidget")
        val keys = WidgetSuggestions.available(installed, onPage, self).map { it.key }
        assertEquals(listOf("pyraclaw", "security"), keys)
        assertTrue(WidgetSuggestions.available(emptySet(), emptySet(), self).isEmpty())
    }

    @Test
    fun offersVictorBotsAndDroidCommandStatusWidgets() {
        val self = "com.victorious.launch"
        val installed =
            setOf(
                WidgetSuggestions.VICTORBOTS to "com.victorious.bots.AskWidget",
                WidgetSuggestions.DROIDCOMMAND to "ai.droidcommand.app.widget.StatusWidgetProvider",
            )
        assertEquals(listOf("victorbots", "droidcommand_status"), WidgetSuggestions.available(installed, emptySet(), self).map { it.key })
    }
}

class SecurityStatusTest {
    @Test
    fun saysWhatIsSetPlainly() {
        val off = com.victorious.launch.core.launcher.SecurityStatus.lines(false, false, 0)
        assertEquals("No screen lock set", off.line1)
        assertEquals("No Island · no apps locked", off.line2)
        assertFalse(off.good)
        val on = com.victorious.launch.core.launcher.SecurityStatus.lines(true, true, 3)
        assertEquals("Screen lock is on", on.line1)
        assertEquals("Island set up · 3 apps locked", on.line2)
        assertTrue(on.good)
        assertEquals("Island set up · 1 app locked", com.victorious.launch.core.launcher.SecurityStatus.lines(true, true, 1).line2)
    }
}
