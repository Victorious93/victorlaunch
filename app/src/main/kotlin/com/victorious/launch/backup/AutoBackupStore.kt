package com.victorious.launch.backup

import android.content.Context
import com.victorious.launch.core.backup.AutoBackups
import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.prefs.AppSettings
import java.io.File

/**
 * The last [AutoBackups.KEEP] launcher backups, in VictorLaunch's private app storage (not on shared
 * storage, and not in Android's cloud backup: allowBackup is false). Written with the same export
 * as Export to file, so the same secret checks apply.
 */
object AutoBackupStore {
    private fun dir(context: Context): File = File(context.filesDir, "auto-backups").apply { mkdirs() }

    private fun names(context: Context): List<String> = dir(context).list()?.toList().orEmpty()

    fun list(context: Context): List<AutoBackups.Entry> = AutoBackups.list(names(context))

    /** Writes one backup now and drops the oldest past the limit. Returns false if it couldn't be written. */
    fun save(context: Context, settings: AppSettings, reason: AutoBackups.Reason, nowMs: Long = System.currentTimeMillis()): Boolean =
        runCatching {
            val json = ConfigBackupCodec.exportJson(settings.backupPreferences())
            val d = dir(context)
            val target = File(d, AutoBackups.fileName(nowMs, reason))
            val tmp = File(d, target.name + ".tmp")
            tmp.writeText(json)
            check(tmp.renameTo(target)) { "rename failed" }
            AutoBackups.toDelete(names(context)).forEach { File(d, it).delete() }
            true
        }.getOrDefault(false)

    /** The daily backup, when one is due. Cheap to call on every resume. */
    fun saveDailyIfDue(context: Context, settings: AppSettings) {
        val now = System.currentTimeMillis()
        if (AutoBackups.dailyDue(names(context), now)) save(context, settings, AutoBackups.Reason.DAILY, now)
    }

    /** The saved JSON, or null if the file is gone or isn't one of ours. */
    fun read(context: Context, entry: AutoBackups.Entry): String? {
        if (AutoBackups.parse(entry.fileName) == null) return null
        return runCatching { File(dir(context), entry.fileName).readText() }.getOrNull()
    }
}
