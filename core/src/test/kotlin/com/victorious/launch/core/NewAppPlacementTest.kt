package com.victorious.launch.core

import com.victorious.launch.core.launcher.NewAppPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewAppPlacementTest {
    @Test
    fun firstPassOnlySetsTheWatermark() {
        val plan = NewAppPlacement.plan(listOf("a" to 100L, "b" to 200L), watermarkMs = 0L, placed = emptySet(), hidden = emptySet())
        assertTrue(plan.toPin.isEmpty())
        assertEquals(200L, plan.watermarkMs)
    }

    @Test
    fun addsOnlyAppsNewerThanTheWatermarkThatAreNotPlacedOrHidden() {
        val installs = listOf("old" to 50L, "onHome" to 150L, "hidden" to 160L, "new1" to 170L, "new2" to 120L, "new2" to 120L)
        val plan = NewAppPlacement.plan(installs, watermarkMs = 100L, placed = setOf("onHome"), hidden = setOf("hidden"))
        assertEquals(listOf("new2", "new1"), plan.toPin)
        assertEquals(170L, plan.watermarkMs)
    }

    @Test
    fun capsABulkRestoreAndStillMovesTheWatermark() {
        val installs = (1..30).map { "p$it" to (1000L + it) }
        val plan = NewAppPlacement.plan(installs, watermarkMs = 1000L, placed = emptySet(), hidden = emptySet())
        assertEquals(NewAppPlacement.MAX_PER_PASS, plan.toPin.size)
        assertEquals("p1", plan.toPin.first())
        assertEquals(1030L, plan.watermarkMs)
    }

    @Test
    fun nothingNewKeepsTheWatermark() {
        val plan = NewAppPlacement.plan(listOf("a" to 10L), watermarkMs = 500L, placed = emptySet(), hidden = emptySet())
        assertTrue(plan.toPin.isEmpty())
        assertEquals(500L, plan.watermarkMs)
    }
}
