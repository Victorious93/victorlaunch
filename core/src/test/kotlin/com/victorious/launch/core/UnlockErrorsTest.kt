package com.victorious.launch.core

import com.victorious.launch.core.lockdown.UnlockErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockErrorsTest {
    @Test
    fun closingThePromptYourselfStaysQuiet() {
        assertFalse(UnlockErrors.shouldTell(UnlockErrors.ERROR_USER_CANCELED))
        assertFalse(UnlockErrors.shouldTell(UnlockErrors.ERROR_NEGATIVE_BUTTON))
    }

    @Test
    fun androidClosingThePromptIsReported() {
        assertTrue(UnlockErrors.shouldTell(UnlockErrors.ERROR_CANCELED))
        assertTrue(UnlockErrors.shouldTell(UnlockErrors.ERROR_LOCKOUT))
        assertTrue(UnlockErrors.shouldTell(1))
        assertEquals(
            "Unlock Chrome didn't finish: Android closed the prompt, tap again.",
            UnlockErrors.message("Unlock Chrome", UnlockErrors.ERROR_CANCELED, ""),
        )
        assertEquals(
            "Unlock Chrome didn't finish: Fingerprint hardware not available.",
            UnlockErrors.message("Unlock Chrome", 1, "Fingerprint hardware not available."),
        )
    }
}
