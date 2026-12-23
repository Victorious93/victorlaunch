package com.victorious.launch.core.backup

/**
 * Automatic launcher backups kept on the phone: one a day and one before every import, newest
 * [KEEP] only. Files are named `auto-<millis>-<reason>.json`, so the name alone gives the time
 * and the reason and sorting by name sorts by time.
 */
object AutoBackups {
    const val KEEP = 5
    const val DAY_MS = 24L * 60 * 60 * 1000
    private val NAME = Regex("""^auto-(\d{10,16})-(daily|import|restore)\.json$""")

    enum class Reason(val tag: String, val label: String) {
        DAILY("daily", "Daily"),
        BEFORE_IMPORT("import", "Before an import"),
        BEFORE_RESTORE("restore", "Before a restore"),
    }

    data class Entry(val fileName: String, val atMs: Long, val reason: Reason)

    fun fileName(atMs: Long, reason: Reason): String = "auto-$atMs-${reason.tag}.json"

    /** Parses a file name made by [fileName]; anything else is not an automatic backup. */
    fun parse(fileName: String): Entry? {
        val m = NAME.matchEntire(fileName) ?: return null
        val at = m.groupValues[1].toLongOrNull() ?: return null
        val reason = Reason.entries.firstOrNull { it.tag == m.groupValues[2] } ?: return null
        return Entry(fileName, at, reason)
    }

    /** Automatic backups among [fileNames], newest first. */
    fun list(fileNames: Collection<String>): List<Entry> = fileNames.mapNotNull(::parse).sortedByDescending { it.atMs }

    /** Files to delete so only the newest [keep] stay. Other files are never touched. */
    fun toDelete(fileNames: Collection<String>, keep: Int = KEEP): List<String> = list(fileNames).drop(keep).map { it.fileName }

    /** Whether a daily backup is due: none yet, the last is a day old, or the clock went back. */
    fun dailyDue(fileNames: Collection<String>, nowMs: Long): Boolean {
        val last = list(fileNames).firstOrNull { it.reason == Reason.DAILY } ?: return true
        val age = nowMs - last.atMs
        return age >= DAY_MS || age < 0
    }
}
