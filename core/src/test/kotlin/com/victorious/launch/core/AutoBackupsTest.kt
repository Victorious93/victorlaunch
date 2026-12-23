package com.victorious.launch.core

import com.victorious.launch.core.backup.AutoBackups
import com.victorious.launch.core.backup.AutoBackups.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupsTest {
    private val day = AutoBackups.DAY_MS

    @Test
    fun namesRoundTripAndForeignFilesAreIgnored() {
        val n = AutoBackups.fileName(1_766_000_000_000, Reason.BEFORE_IMPORT)
        assertEquals(AutoBackups.Entry(n, 1_766_000_000_000, Reason.BEFORE_IMPORT), AutoBackups.parse(n))
        assertNull(AutoBackups.parse("config.export"))
        assertNull(AutoBackups.parse("auto-123-daily.json"))
        assertNull(AutoBackups.parse("auto-1766000000000-other.json"))
        assertNull(AutoBackups.parse("../auto-1766000000000-daily.json"))
    }

    @Test
    fun keepsTheNewestFive() {
        val names = (1..7).map { AutoBackups.fileName(1_700_000_000_000 + it * day, Reason.DAILY) } + "notes.txt"
        val gone = AutoBackups.toDelete(names)
        assertEquals(names.take(2), gone.sorted())
        assertFalse("notes.txt" in gone)
        assertEquals(1_700_000_000_000 + 7 * day, AutoBackups.list(names).first().atMs)
    }

    @Test
    fun dailyIsDueAfterADayOrIfTheClockWentBack() {
        val t = 1_766_000_000_000
        val names = listOf(AutoBackups.fileName(t, Reason.DAILY), AutoBackups.fileName(t + day * 2, Reason.BEFORE_IMPORT))
        assertTrue(AutoBackups.dailyDue(emptyList(), t))
        assertFalse(AutoBackups.dailyDue(names, t + day - 1))
        assertTrue(AutoBackups.dailyDue(names, t + day))
        assertTrue(AutoBackups.dailyDue(names, t - 1000))
    }
}
