package com.victorious.launch.core

import com.victorious.launch.core.guest.GuestMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestModeTest {
    @Test
    fun guestsSeeOnlyAllowedAppsInTheirOrder() {
        val g = GuestMode(true, listOf("c.camera", "a.games", "z.gone"))
        val apps = listOf("a.games", "b.bank", "c.camera", "c.camera")
        assertEquals(listOf("c.camera", "a.games"), g.visible(apps, emptySet()) { it })
        assertEquals(listOf("a.games"), g.visible(apps, setOf("c.camera")) { it })
        assertTrue(g.allows("a.games"))
        assertFalse(g.allows("b.bank"))
        assertFalse(GuestMode(false, listOf("a.games")).allows("a.games"))
    }

    @Test
    fun storageIsTolerant() {
        val g = GuestMode(true, listOf("a.games", "c.camera"))
        assertEquals(g, GuestMode.decode(g.encode()))
        assertEquals(GuestMode(false, listOf("a.games")), GuestMode.decode("off|a.games"))
        assertEquals(listOf("a.games"), GuestMode.decode("on|a.games,bad name,a.games,").allowed)
        assertFalse(GuestMode.decode("on|").enabled)
        assertEquals(GuestMode(), GuestMode.decode(null))
        assertEquals(GuestMode.MAX_APPS, GuestMode.decode("on|" + (1..100).joinToString(",") { "a.p$it" }).allowed.size)
    }

    @Test
    fun needsAScreenLockAndAtLeastOneApp() {
        assertNotNull(GuestMode.startProblem(listOf("a.games"), hasScreenLock = false))
        assertNotNull(GuestMode.startProblem(emptyList(), hasScreenLock = true))
        assertNull(GuestMode.startProblem(listOf("a.games"), hasScreenLock = true))
    }
}
