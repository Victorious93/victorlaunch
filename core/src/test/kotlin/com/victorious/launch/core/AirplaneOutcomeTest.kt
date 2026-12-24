package com.victorious.launch.core

import com.victorious.launch.network.NetworkCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AirplaneOutcomeTest {
    @Test
    fun commandSuccessNeedsNoFallback() {
        assertEquals("airplane on", NetworkCommands.airplaneOutcome(true, "ok", null))
    }

    @Test
    fun settingFallbackIsReportedAsPartial() {
        val out = NetworkCommands.airplaneOutcome(false, "error 255: Unknown command", "ok")
        assertEquals("airplane off by setting only (radios may not restart): error 255: Unknown command", out)
    }

    @Test
    fun bothFailingSaysFailed() {
        val out = NetworkCommands.airplaneOutcome(true, "error 1: x", "error 1: y")
        assertEquals("airplane on failed: error 1: x; setting: error 1: y", out)
    }

    @Test
    fun noProtectedBroadcastIsSent() {
        // Shell (uid 2000) may not send android.intent.action.AIRPLANE_MODE; that step was removed.
        val methods = NetworkCommands::class.java.methods.map { it.name }
        assertFalse("airplaneBroadcast" in methods)
    }
}
