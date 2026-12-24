package com.victorious.launch.core

import com.victorious.launch.core.island.InactivityWipe
import com.victorious.launch.core.island.InactivityWipeSettings
import com.victorious.launch.core.island.UnlockMark
import com.victorious.launch.core.island.WipeClock
import com.victorious.launch.core.island.WipeDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InactivityWipeTest {
    private val hour = InactivityWipeSettings.HOUR_MS
    private val on = InactivityWipeSettings(enabled = true)
    private val wall0 = 1_800_000_000_000L
    private val unlock = UnlockMark(wallMs = wall0, elapsedMs = 5_000L, bootCount = 7)

    private fun sameBoot(afterMs: Long, wallShiftMs: Long = 0L) = WipeClock(wall0 + afterMs + wallShiftMs, 5_000L + afterMs, 7)

    private fun nextBoot(wallAfterMs: Long, sinceBootMs: Long = 60_000L) = WipeClock(wall0 + wallAfterMs, sinceBootMs, 8)

    @Test
    fun offByDefaultAndNeverWipesWhenOff() {
        assertEquals(false, InactivityWipeSettings().enabled)
        assertEquals(72L * hour, InactivityWipeSettings().timeoutMs)
        assertEquals(WipeDecision.Off, InactivityWipe.decide(InactivityWipeSettings(), unlock, sameBoot(1_000L * hour)))
        assertEquals(WipeDecision.Off, InactivityWipe.decide(on, null, sameBoot(1_000L * hour)))
    }

    @Test
    fun wipesOnlyOnceTheFullTimeoutHasPassed() {
        assertTrue(InactivityWipe.decide(on, unlock, sameBoot(72L * hour - 1)) is WipeDecision.Wait)
        assertEquals(WipeDecision.WipeNow, InactivityWipe.decide(on, unlock, sameBoot(72L * hour)))
    }

    @Test
    fun changingTheClockDuringOneBootChangesNothing() {
        // Clock pushed a week ahead after one hour: time since boot still says one hour.
        val ahead = InactivityWipe.decide(on, unlock, sameBoot(hour, wallShiftMs = 7L * 24L * hour)) as WipeDecision.Wait
        assertEquals(71L * hour, ahead.remainingMs)
        // Clock pushed a week back after 72 hours: the wipe is still due.
        assertEquals(WipeDecision.WipeNow, InactivityWipe.decide(on, unlock, sameBoot(72L * hour, wallShiftMs = -7L * 24L * hour)))
    }

    @Test
    fun aDeadlineThatPassedWhileThePhoneWasOffStillWipesAfterTheReboot() {
        // Phone died 10 hours in and came back 80 hours after the unlock.
        assertEquals(WipeDecision.WipeNow, InactivityWipe.decide(on, unlock, nextBoot(wallAfterMs = 80L * hour)))
        // Came back 30 hours after the unlock: 42 hours left, counted from the wall clock.
        val back = InactivityWipe.decide(on, unlock, nextBoot(wallAfterMs = 30L * hour)) as WipeDecision.Wait
        assertEquals(42L * hour, back.remainingMs)
    }

    @Test
    fun aWallClockBehindTheLastUnlockAfterARebootDelaysButNeverWipes() {
        val behind = InactivityWipe.decide(on, unlock, nextBoot(wallAfterMs = -365L * 24L * hour)) as WipeDecision.Wait
        assertEquals(72L * hour, behind.remainingMs)
    }

    @Test
    fun timeSinceBootGoingBackwardsIsTreatedAsAReboot() {
        val odd = WipeClock(wall0 + 80L * hour, elapsedMs = 1_000L, bootCount = 7)
        assertEquals(WipeDecision.WipeNow, InactivityWipe.decide(on, unlock, odd))
    }

    @Test
    fun warnsAt24HoursAnd1HourOnceEach() {
        val early = InactivityWipe.decide(on, unlock, sameBoot(10L * hour)) as WipeDecision.Wait
        assertEquals(null, early.warning)
        assertEquals(38L * hour, early.checkAgainInMs) // until 24 h remain
        val day = InactivityWipe.decide(on, unlock, sameBoot(48L * hour)) as WipeDecision.Wait
        assertEquals(24L * hour, day.warning)
        assertEquals(23L * hour, day.checkAgainInMs) // until 1 h remains
        val dayShown = InactivityWipe.decide(on, unlock, sameBoot(48L * hour), warned = setOf(24L * hour)) as WipeDecision.Wait
        assertEquals(null, dayShown.warning)
        val lastHour = InactivityWipe.decide(on, unlock, sameBoot(71L * hour + 30L * 60_000L), warned = setOf(24L * hour)) as WipeDecision.Wait
        assertEquals(hour, lastHour.warning)
        assertEquals(30L * 60_000L, lastHour.checkAgainInMs) // until the wipe
        // A check that skipped the 24 h mark shows only the nearest warning.
        val skipped = InactivityWipe.decide(on, unlock, sameBoot(71L * hour + 30L * 60_000L)) as WipeDecision.Wait
        assertEquals(hour, skipped.warning)
    }

    @Test
    fun aShortTimeoutSkipsWarningsLongerThanItself() {
        val short = InactivityWipeSettings(enabled = true, timeoutMs = 12L * hour)
        val d = InactivityWipe.decide(short, unlock, sameBoot(hour)) as WipeDecision.Wait
        assertEquals(null, d.warning)
        assertEquals(10L * hour, d.checkAgainInMs) // until 1 h remains, no 24 h warning
    }

    @Test
    fun settingsFromDroidCommandAreChecked() {
        assertEquals(InactivityWipeSettings(true, 72L * hour), InactivityWipe.parseSettings(true, null).getOrThrow())
        assertEquals(InactivityWipeSettings(false, 48L * hour), InactivityWipe.parseSettings(false, 48).getOrThrow())
        assertEquals(InactivityWipeSettings(true, 720L * hour), InactivityWipe.parseSettings(true, 720L).getOrThrow())
        listOf<Pair<Any?, Any?>>(
            null to 72,
            "true" to 72,
            true to 1,
            true to 721,
            true to -5,
            true to 2.5,
            true to "72",
        ).forEach { (enabled, hours) ->
            assertTrue("$enabled $hours", InactivityWipe.parseSettings(enabled, hours).isFailure)
        }
    }
}
