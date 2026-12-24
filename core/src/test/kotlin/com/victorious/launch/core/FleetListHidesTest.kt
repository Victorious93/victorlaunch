package com.victorious.launch.core

import com.victorious.launch.core.fleet.FleetListHides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FleetListHidesTest {
    @Test
    fun hideAndRefreshRoundTrip() {
        val hidden = FleetListHides.hide(emptySet(), listOf("com.victorious.victoryped"))
        assertTrue(FleetListHides.isHidden(hidden, listOf("com.victorious.victoryped")))
        assertEquals(hidden, FleetListHides.decode(FleetListHides.encode(hidden)))
        assertTrue(FleetListHides.restoreAll().isEmpty())
    }

    @Test
    fun anyPackageOfAnAppHidesIt() {
        val hidden = FleetListHides.hide(emptySet(), listOf("com.victorious.mesh"))
        assertTrue(FleetListHides.isHidden(hidden, listOf("com.victorious.mesh.debug", "com.victorious.mesh")))
        assertEquals(1, FleetListHides.hiddenCount(hidden, listOf(listOf("com.victorious.mesh"), listOf("com.victorious.sms"))))
    }

    @Test
    fun junkIsDropped() {
        assertTrue(FleetListHides.decode("not json").isEmpty())
        assertTrue(FleetListHides.decode(null).isEmpty())
        assertEquals(setOf("com.a.b"), FleetListHides.decode("[\"com.a.b\", \"no spaces allowed\", \"\"]"))
        assertFalse(FleetListHides.isHidden(FleetListHides.hide(emptySet(), listOf("bad name")), listOf("bad name")))
    }
}
