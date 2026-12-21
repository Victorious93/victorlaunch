package com.victorious.launch.core

import com.victorious.launch.core.search.CustomShortcut
import com.victorious.launch.core.search.CustomShortcuts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomShortcutsTest {
    private val yt = CustomShortcut("yt", "https://m.youtube.com/results?search_query=%s")
    private val mail = CustomShortcut("Mail mom", "mailto:mom@example.com")
    private val news = CustomShortcut("News", "https://news.example.org/")

    @Test
    fun allowsPlainLinks() {
        assertNull(CustomShortcuts.problem("yt", yt.link))
        assertNull(CustomShortcuts.problem("Mail mom", mail.link))
        assertNull(CustomShortcuts.problem("Home", "geo:0,0?q=home"))
        assertNull(CustomShortcuts.problem("Store", "market://details?id=org.example"))
    }

    @Test
    fun refusesRiskyOrBrokenLinks() {
        assertNotNull(CustomShortcuts.problem("x", "intent:#Intent;component=a/.B;end"))
        assertNotNull(CustomShortcuts.problem("x", "file:///sdcard/a.txt"))
        assertNotNull(CustomShortcuts.problem("x", "content://com.example/data"))
        assertNotNull(CustomShortcuts.problem("x", "javascript:alert(1)"))
        assertNotNull(CustomShortcuts.problem("x", "https://"))
        assertNotNull(CustomShortcuts.problem("x", "https://a.com/%s/%s"))
        assertNotNull(CustomShortcuts.problem("x", "https://a.com/a b"))
        assertNotNull(CustomShortcuts.problem("", "https://a.com"))
        assertNotNull(CustomShortcuts.problem("a\tb", "https://a.com"))
    }

    @Test
    fun roundTripSkipsBadLinesAndDuplicates() {
        val text = CustomShortcuts.encode(listOf(yt, mail, CustomShortcut("bad", "file:///x")))
        val raw = text + "\nYT\thttps://other.example\nnot a line"
        assertEquals(listOf(yt, mail), CustomShortcuts.decode(raw))
        assertTrue(CustomShortcuts.decode(null).isEmpty())
    }

    @Test
    fun upsertReplacesByNameAndRemoveWorks() {
        val list = CustomShortcuts.upsert(listOf(yt, news), CustomShortcut(" NEWS ", "https://n.example"))
        assertEquals(listOf(yt, CustomShortcut("NEWS", "https://n.example")), list)
        assertEquals(listOf(yt), CustomShortcuts.remove(list, "news"))
        assertEquals(list, CustomShortcuts.upsert(list, CustomShortcut("bad", "javascript:x")))
    }

    @Test
    fun nameWithWordsFillsPlaceholder() {
        val hits = CustomShortcuts.search(listOf(yt, news), "yt cat videos")
        assertEquals(1, hits.size)
        assertEquals("https://m.youtube.com/results?search_query=cat%20videos", hits[0].uri)
        assertEquals("cat videos", hits[0].extra)
    }

    @Test
    fun namesMatchLikeAppLabels() {
        val hits = CustomShortcuts.search(listOf(yt, mail, news), "mail")
        assertEquals("Mail mom", hits.first().shortcut.name)
        assertEquals("mailto:mom@example.com", hits.first().uri)
        assertEquals("https://m.youtube.com/results?search_query=", CustomShortcuts.search(listOf(yt), "yt").first().uri)
        assertTrue(CustomShortcuts.search(listOf(yt, news), "zzz").isEmpty())
        assertTrue(CustomShortcuts.search(listOf(yt), "  ").isEmpty())
    }

    @Test
    fun fillEncodes() {
        assertEquals("https://a.com/?q=a%26b%20c", CustomShortcuts.fill("https://a.com/?q=%s", "a&b c"))
        assertEquals("https://a.com/", CustomShortcuts.fill("https://a.com/", "x"))
    }
}
