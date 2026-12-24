package com.victorious.launch.core

import com.victorious.launch.core.launcher.PinIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinIdsTest {
    @Test
    fun personalPinsStayPlainPackageNames() {
        assertEquals("com.termux", PinIds.of("com.termux", isWorkProfile = false, userSerial = 0))
        assertFalse(PinIds.isWork("com.termux"))
    }

    @Test
    fun workPinsCarryTheProfileSerial() {
        val id = PinIds.of("com.termux", isWorkProfile = true, userSerial = 10)
        assertEquals("com.termux@work10", id)
        assertTrue(PinIds.isWork(id))
        assertEquals("com.termux", PinIds.packageOf(id))
        // The same package in both profiles gives two different pins.
        assertFalse(id == PinIds.of("com.termux", false, 0))
    }
}
