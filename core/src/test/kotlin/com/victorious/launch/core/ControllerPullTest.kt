package com.victorious.launch.core

import com.victorious.launch.core.status.ControllerPull
import com.victorious.launch.core.status.PullGate
import com.victorious.launch.core.status.StatusFreshness
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerPullTest {
    @Test
    fun onlyOnePullAtATime() {
        val gate = PullGate()
        assertTrue(gate.tryEnter())
        assertFalse("a second pull must wait for the first", gate.tryEnter())
        assertTrue(gate.busy())
        gate.leave()
        assertFalse(gate.busy())
        assertTrue(gate.tryEnter())
    }

    @Test
    fun aSilentControllerIsGivenUpOnBeforeTheNextPull() {
        assertTrue(ControllerPull.TIMEOUT_MS < StatusFreshness.PULL_INTERVAL_MS)
    }

    @Test
    fun widgetAlarmIsRareAndOnlyWithWidgets() {
        assertTrue(ControllerPull.WIDGET_ALARM_MS >= 15L * 60L * 1000L)
        assertFalse(ControllerPull.widgetAlarmNeeded(0))
        assertTrue(ControllerPull.widgetAlarmNeeded(1))
    }
}
