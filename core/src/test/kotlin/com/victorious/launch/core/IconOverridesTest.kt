package com.victorious.launch.core

import com.victorious.launch.core.launcher.IconOverride
import com.victorious.launch.core.launcher.IconOverrides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconOverridesTest {
    @Test
    fun cleanTrimsAndValidates() {
        assertEquals(IconOverride(null, null, "My Chat"), IconOverrides.clean(IconOverride(label = "  My   Chat ")))
        assertNull(IconOverrides.clean(IconOverride(label = "   ")))
        assertEquals(
            IconOverride("com.pack.icons", "whatsapp_alt", null),
            IconOverrides.clean(IconOverride("com.pack.icons", "whatsapp_alt")),
        )
        // An icon needs both a valid pack and a valid drawable name.
        assertNull(IconOverrides.clean(IconOverride("com.pack.icons", "../evil")))
        assertEquals(IconOverride(null, null, "X"), IconOverrides.clean(IconOverride("not a pkg", "ok", "X")))
        assertEquals(IconOverrides.MAX_LABEL, IconOverrides.clean(IconOverride(label = "a".repeat(99)))!!.label!!.length)
    }

    @Test
    fun roundTripAndSet() {
        var m = IconOverrides.set(emptyMap(), "com.whatsapp", IconOverride(label = "Chat"))
        m = IconOverrides.set(m, "org.mozilla.firefox", IconOverride("com.pack.icons", "firefox_dark"))
        assertEquals(m, IconOverrides.decode(IconOverrides.encode(m)))
        assertTrue(IconOverrides.set(m, "com.whatsapp", null).keys == setOf("org.mozilla.firefox"))
        assertTrue(IconOverrides.set(m, "com.whatsapp", IconOverride(label = " ")).keys == setOf("org.mozilla.firefox"))
    }

    @Test
    fun decodeIsTolerant() {
        assertTrue(IconOverrides.decode("not json").isEmpty())
        assertTrue(IconOverrides.decode(null).isEmpty())
        val raw = """{"bad key":{"label":"x"},"a.b":{"label":"ok","extra":1},"c.d":{"drawable":"x"}}"""
        assertEquals(mapOf("a.b" to IconOverride(label = "ok")), IconOverrides.decode(raw))
    }

    @Test
    fun filterDrawables() {
        val names = listOf("whatsapp", "whatsapp_alt", "chrome", "chrome_dev", "calendar_whatsapp", "chrome")
        assertEquals(listOf("whatsapp", "whatsapp_alt", "calendar_whatsapp"), IconOverrides.filterDrawables(names, "whats"))
        assertEquals(listOf("chrome_dev"), IconOverrides.filterDrawables(names, "dev chrome"))
        assertEquals(5, IconOverrides.filterDrawables(names, "").size)
        assertEquals(2, IconOverrides.filterDrawables(names, "", limit = 2).size)
    }
}
