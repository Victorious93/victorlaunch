package com.victorious.launch.core

import com.victorious.launch.core.setup.SetupGuide
import com.victorious.launch.core.setup.SetupStep
import com.victorious.launch.core.setup.StepState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupGuideTest {
    @Test
    fun freshInstallOpensTheGuide() {
        val state = SetupGuide.resolve(stored = null, freshInstall = true, isDefaultHome = false)
        assertEquals(SetupGuide.STATE_PENDING, state)
        assertTrue(SetupGuide.shouldAutoOpen(state))
    }

    @Test
    fun updateThatIsNotHomeYetOpensTheGuide() {
        assertEquals(SetupGuide.STATE_PENDING, SetupGuide.resolve(null, freshInstall = false, isDefaultHome = false))
    }

    @Test
    fun updateAlreadyInUseStaysQuiet() {
        val state = SetupGuide.resolve(null, freshInstall = false, isDefaultHome = true)
        assertEquals(SetupGuide.STATE_EXISTING, state)
        assertFalse(SetupGuide.shouldAutoOpen(state))
    }

    @Test
    fun finishedOrSkippedNeverOpensAgain() {
        for (stored in listOf(SetupGuide.STATE_FINISHED, SetupGuide.STATE_SKIPPED, SetupGuide.STATE_EXISTING)) {
            val state = SetupGuide.resolve(stored, freshInstall = true, isDefaultHome = false)
            assertEquals(stored, state)
            assertFalse(SetupGuide.shouldAutoOpen(state))
        }
    }

    @Test
    fun unknownStoredValueIsDecidedAgain() {
        assertEquals(SetupGuide.STATE_PENDING, SetupGuide.resolve("garbage", freshInstall = true, isDefaultHome = true))
    }

    @Test
    fun stateOrderDoneBeatsUnavailableBeatsSkipped() {
        val s = SetupStep.WORK_PROFILE
        assertEquals(StepState.DONE, SetupGuide.stateOf(s, setOf(s), setOf(s), setOf(s)))
        assertEquals(StepState.UNAVAILABLE, SetupGuide.stateOf(s, emptySet(), setOf(s), setOf(s)))
        assertEquals(StepState.SKIPPED, SetupGuide.stateOf(s, emptySet(), emptySet(), setOf(s)))
        assertEquals(StepState.TODO, SetupGuide.stateOf(s, emptySet(), emptySet(), emptySet()))
    }

    @Test
    fun progressLeavesOutStepsThePhoneCannotDo() {
        val states =
            SetupGuide.states(
                done = setOf(SetupStep.HOME, SetupStep.NOTIFICATIONS),
                unavailable = setOf(SetupStep.WORK_PROFILE),
                skipped = setOf(SetupStep.SHIZUKU),
            )
        assertEquals(2 to SetupGuide.steps.size - 1, SetupGuide.progress(states))
    }

    @Test
    fun nextTodoSkipsHandledSteps() {
        val done = SetupGuide.steps.toSet() - SetupStep.DROIDCOMMAND
        val states = SetupGuide.states(done, emptySet(), emptySet())
        val idx = SetupGuide.nextTodo(states, from = 0)
        assertEquals(SetupStep.DROIDCOMMAND, SetupGuide.steps[idx!!])
        assertNull(SetupGuide.nextTodo(states, from = idx))
    }

    @Test
    fun recommendedLeftListsOnlyRecommendedTodos() {
        val states = SetupGuide.states(done = emptySet(), unavailable = emptySet(), skipped = setOf(SetupStep.HIDE_AND_LOCK))
        assertEquals(listOf(SetupStep.HOME), SetupGuide.recommendedLeft(states))
    }

    @Test
    fun skippedRoundTripsAndDropsUnknownKeys() {
        val skipped = setOf(SetupStep.SHIZUKU, SetupStep.HOME)
        val raw = SetupGuide.encodeSkipped(skipped)
        assertEquals("home,shizuku", raw)
        assertEquals(skipped, SetupGuide.decodeSkipped("$raw,nope,,"))
        assertTrue(SetupGuide.decodeSkipped(null).isEmpty())
    }

    @Test
    fun stepKeysAreUnique() {
        assertEquals(SetupStep.entries.size, SetupStep.entries.map { it.key }.toSet().size)
    }

    @Test
    fun handledCountsEverythingButTodo() {
        assertTrue(SetupGuide.isHandled(StepState.DONE))
        assertTrue(SetupGuide.isHandled(StepState.SKIPPED))
        assertTrue(SetupGuide.isHandled(StepState.UNAVAILABLE))
        assertFalse(SetupGuide.isHandled(StepState.TODO))
    }
}
