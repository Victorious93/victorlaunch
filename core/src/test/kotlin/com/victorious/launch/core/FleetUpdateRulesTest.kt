package com.victorious.launch.core

import com.victorious.launch.core.fleet.FleetInstallRoute
import com.victorious.launch.core.fleet.FleetRouteInputs
import com.victorious.launch.core.fleet.FleetUpdateFailure
import com.victorious.launch.core.fleet.FleetUpdateRules
import com.victorious.launch.core.fleet.FleetUpdateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetUpdateRulesTest {
    private val base =
        FleetRouteInputs(
            sdkInt = 34,
            isUpdate = true,
            weAreInstaller = true,
            silentAllowed = true,
            shizukuReady = false,
            rootAllowed = false,
        )

    @Test
    fun shizukuThenRootThenSession() {
        val routes = FleetUpdateRules.routes(base.copy(shizukuReady = true, rootAllowed = true))
        assertEquals(listOf(FleetInstallRoute.SHIZUKU, FleetInstallRoute.ROOT, FleetInstallRoute.SESSION_NO_PROMPT), routes)
    }

    @Test
    fun switchOffSkipsPrivilegedRoutes() {
        val routes = FleetUpdateRules.routes(base.copy(silentAllowed = false, shizukuReady = true, rootAllowed = true))
        assertEquals(listOf(FleetInstallRoute.SESSION_NO_PROMPT), routes)
    }

    @Test
    fun sessionAlwaysLast() {
        listOf(base, base.copy(shizukuReady = true), base.copy(rootAllowed = true), base.copy(sdkInt = 26, isUpdate = false)).forEach {
            val last = FleetUpdateRules.routes(it).last()
            assertTrue(last == FleetInstallRoute.SESSION_PROMPT || last == FleetInstallRoute.SESSION_NO_PROMPT)
        }
    }

    @Test
    fun noPromptNeedsAndroid12UpdateAndInstallerOfRecord() {
        assertEquals(FleetInstallRoute.SESSION_NO_PROMPT, FleetUpdateRules.sessionRoute(base))
        assertEquals(FleetInstallRoute.SESSION_PROMPT, FleetUpdateRules.sessionRoute(base.copy(sdkInt = 30)))
        assertEquals(FleetInstallRoute.SESSION_PROMPT, FleetUpdateRules.sessionRoute(base.copy(isUpdate = false)))
        assertEquals(FleetInstallRoute.SESSION_PROMPT, FleetUpdateRules.sessionRoute(base.copy(weAreInstaller = false)))
        assertTrue(FleetUpdateRules.requestNoPrompt(31))
        assertFalse(FleetUpdateRules.requestNoPrompt(30))
    }

    @Test
    fun onlyNetworkFailuresRetryAndOnlyTwice() {
        assertTrue(FleetUpdateRules.shouldRetry(FleetUpdateFailure.NETWORK, 0))
        assertTrue(FleetUpdateRules.shouldRetry(FleetUpdateFailure.NETWORK, 1))
        assertFalse(FleetUpdateRules.shouldRetry(FleetUpdateFailure.NETWORK, 2))
        assertFalse(FleetUpdateRules.shouldRetry(FleetUpdateFailure.REFUSED, 0))
        assertFalse(FleetUpdateRules.shouldRetry(FleetUpdateFailure.INSTALL, 0))
        assertFalse(FleetUpdateRules.shouldRetry(FleetUpdateFailure.NOT_IN_FEED, 0))
    }

    @Test
    fun pmArgvIsFixedAndValidated() {
        assertEquals(
            listOf("pm", "install", "-r", "-S", "1234", "-i", "com.victorious.launch", "--user", "current"),
            FleetUpdateRules.pmInstallArgv(1234, "com.victorious.launch"),
        )
        assertThrows { FleetUpdateRules.pmInstallArgv(0, "com.victorious.launch") }
        assertThrows { FleetUpdateRules.pmInstallArgv(10, "com.x; reboot") }
    }

    @Test
    fun pmOutputParsing() {
        assertTrue(FleetUpdateRules.pmSucceeded("Performing Streamed Install\nSuccess\n"))
        assertFalse(FleetUpdateRules.pmSucceeded("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match]"))
        assertEquals(
            "INSTALL_FAILED_UPDATE_INCOMPATIBLE",
            FleetUpdateRules.pmFailureReason("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match]"),
        )
        assertEquals("error: su unavailable", FleetUpdateRules.pmFailureReason("error: su unavailable"))
        assertEquals("no output", FleetUpdateRules.pmFailureReason(""))
    }

    @Test
    fun statesKnowWhenTheyHoldTheRow() {
        assertTrue(FleetUpdateState.Queued.running)
        assertTrue(FleetUpdateState.Downloading(1, 2).running)
        assertTrue(FleetUpdateState.NeedsConfirm.running)
        assertFalse(FleetUpdateState.Done(FleetInstallRoute.SHIZUKU, asked = false).running)
        assertFalse(FleetUpdateState.Failed(FleetUpdateFailure.NETWORK, "x").running)
        assertEquals(0.5f, FleetUpdateState.Downloading(5, 10).fraction)
        assertEquals(0f, FleetUpdateState.Downloading(5, 0).fraction)
    }

    @Test
    fun descriptionsNameTheRoute() {
        assertEquals("Termux installed without a prompt (Shizuku)", FleetUpdateState.Done(FleetInstallRoute.SHIZUKU, asked = false).describe("Termux"))
        assertEquals("Termux installed", FleetUpdateState.Done(FleetInstallRoute.SESSION_PROMPT, asked = true).describe("Termux"))
        assertEquals("Termux: downloading 1 of 2 MB", FleetUpdateState.Downloading(1024 * 1024, 2 * 1024 * 1024).describe("Termux"))
    }

    private fun assertThrows(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("expected IllegalArgumentException")
    }
}
