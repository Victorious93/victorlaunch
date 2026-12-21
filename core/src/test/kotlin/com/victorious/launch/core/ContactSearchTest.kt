package com.victorious.launch.core

import com.victorious.launch.core.search.ContactRow
import com.victorious.launch.core.search.ContactSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactSearchTest {
    private val rows =
        listOf(
            ContactRow(1, "k1", "Ada Lovelace", "+1 (555) 010-2000"),
            ContactRow(1, "k1", "Ada Lovelace", "+1 555 010 9999"),
            ContactRow(2, "k2", "Alan Turing", "555-0103"),
            ContactRow(3, "k3", "Grace Hopper", "+44 20 7946 0000"),
            ContactRow(4, "k4", "Adam Smith", "555-0199"),
            ContactRow(5, "k5", "", ""),
        )

    @Test
    fun nameSearchRanksPrefixFirstAndDedupes() {
        val hits = ContactSearch.rank(rows, "ada")
        // Shorter names win ties on a prefix match, like app search.
        assertEquals(listOf("Adam Smith", "Ada Lovelace"), hits.map { it.name })
        assertEquals(1, hits.count { it.contactId == 1L })
    }

    @Test
    fun wordPrefixAndInitials() {
        assertEquals("Grace Hopper", ContactSearch.rank(rows, "hop").first().name)
        assertEquals("Alan Turing", ContactSearch.rank(rows, "at").first().name)
    }

    @Test
    fun numberSearch() {
        assertTrue(ContactSearch.isNumberQuery("010-2000"))
        assertFalse(ContactSearch.isNumberQuery("12"))
        assertFalse(ContactSearch.isNumberQuery("ada 555"))
        val hits = ContactSearch.rank(rows, "2000")
        assertEquals(1, hits.size)
        assertEquals("+1 (555) 010-2000", hits.first().phone)
        assertEquals(
            listOf("Ada Lovelace", "Adam Smith", "Alan Turing"),
            ContactSearch.rank(rows, "555-01").map { it.name },
        )
    }

    @Test
    fun limitsAndBlank() {
        assertEquals(1, ContactSearch.rank(rows, "a", limit = 1).size)
        assertTrue(ContactSearch.rank(rows, " ").isEmpty())
        assertTrue(ContactSearch.rank(rows, "zzz").isEmpty())
    }
}
