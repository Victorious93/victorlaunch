package com.victorious.launch.backup

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.net.Uri
import com.victorious.launch.core.backup.AutoBackups
import com.victorious.launch.core.backup.BackupConflictPolicy
import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.FullBackup
import com.victorious.launch.core.backup.ImportReport
import com.victorious.launch.core.launcher.WidgetStyles
import com.victorious.launch.launcher.WidgetHostHolder
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.prefs.WidgetStyleStore
import java.io.File

/**
 * Zip backups ([FullBackup]): writes one to a file you pick, reads one back for a preview, and
 * applies it once you confirm. Before applying, a zip of what's on the phone now goes to
 * private storage (the last [KEEP_SAFETY] are kept), so a restore can be undone.
 */
object FullBackupStore {
    const val KEEP_SAFETY = 3
    private const val SAFETY_PREFIX = "before-restore-"

    /** A backup read from a file, ready to preview. */
    data class Pending(
        val contents: FullBackup.Contents,
        val report: ImportReport,
        val plan: FullBackup.WidgetPlan,
        /** App names for [FullBackup.WidgetPlan.missing], for the preview. */
        val missingLabels: List<String>,
        val settingsChanges: List<String>,
        val fromSafetyCopy: Boolean,
    )

    fun build(context: Context, settings: AppSettings, nowMs: Long = System.currentTimeMillis()): FullBackup.Contents {
        val prefs = settings.backupPreferences()
        val manager = AppWidgetManager.getInstance(context)
        val styles = WidgetStyleStore(context)
        val ids = (FullBackup.layoutWidgetIds(prefs.workspace) + listOfNotNull(settings.dockWidgetId())).distinct()
        val widgets =
            ids.map { id ->
                val provider = runCatching { manager.getAppWidgetInfo(id)?.provider?.flattenToString() }.getOrNull()
                FullBackup.WidgetRecord(id, provider, WidgetStyles.encode(styles.get(id)))
            }
        return FullBackup.Contents(
            createdAtMs = nowMs,
            appVersion = appVersion(context),
            launcherJson = ConfigBackupCodec.exportJson(prefs),
            settings = settings.backupSettings(),
            widgets = widgets,
        )
    }

    /** Writes a zip backup to [uri]. Throws if it can't be written or would hold a secret. */
    fun export(context: Context, settings: AppSettings, uri: Uri) {
        val bytes = FullBackup.toBytes(build(context, settings))
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Could not write the file")
        out.use { it.write(bytes) }
    }

    /** Reads the zip at [uri] and works out what restoring it would change. Nothing is written. */
    fun preview(context: Context, settings: AppSettings, uri: Uri): Pending {
        val contents =
            context.contentResolver.openInputStream(uri)?.use { FullBackup.read(it) }
                ?: error("Could not read the file")
        return preview(context, settings, contents, fromSafetyCopy = false)
    }

    private fun preview(context: Context, settings: AppSettings, contents: FullBackup.Contents, fromSafetyCopy: Boolean): Pending {
        val report =
            ConfigBackupCodec.import(
                live = settings.backupPreferences(),
                incomingJson = contents.launcherJson,
                dryRun = true,
                policy = BackupConflictPolicy.OVERWRITE,
                confirmed = false,
            )
        val incoming = report.preferences ?: error("This backup's layout can't be read")
        val plan =
            FullBackup.planWidgets(
                contents.widgets,
                FullBackup.layoutWidgetIds(incoming.workspace),
                hostProviders(context),
            )
        val pm = context.packageManager
        val labels =
            plan.missing.map { rec ->
                val pkg = rec.providerPackage
                if (pkg == null) {
                    "A widget"
                } else {
                    runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                }
            }
        return Pending(
            contents = contents,
            report = report,
            plan = plan,
            missingLabels = labels,
            settingsChanges = FullBackup.settingsChanges(settings.backupSettings(), contents.settings),
            fromSafetyCopy = fromSafetyCopy,
        )
    }

    /**
     * Applies [pending]: first keeps a zip and a JSON copy of what's on the phone now, then the
     * layout (without widgets this phone can't show), the settings, and the widget looks.
     * External control stays off. Returns false if the safety copy couldn't be written, in which
     * case nothing was changed.
     */
    fun apply(context: Context, settings: AppSettings, pending: Pending): Boolean {
        if (!saveSafetyCopy(context, settings)) return false
        AutoBackupStore.save(context, settings, AutoBackups.Reason.BEFORE_RESTORE)
        val incoming = pending.report.preferences ?: return false
        val prefs =
            FullBackup.dropWidgets(incoming, pending.plan.missing.map { it.widgetId })
                .copy(externalControlEnabled = false)
        settings.applyPreferences(prefs)
        settings.applyBackupSettings(pending.contents.settings)
        val styles = WidgetStyleStore(context)
        pending.plan.restyle.forEach { (id, style) -> styles.set(id, WidgetStyles.decode(style)) }
        settings.setExternalControlEnabled(false)
        return true
    }

    /** The newest safety copy, as a preview, or null when there is none. */
    fun previewLastSafetyCopy(context: Context, settings: AppSettings): Pending? {
        val file = safetyCopies(context).firstOrNull() ?: return null
        val contents = file.inputStream().use { FullBackup.read(it) }
        return preview(context, settings, contents, fromSafetyCopy = true)
    }

    fun hasSafetyCopy(context: Context): Boolean = safetyCopies(context).isNotEmpty()

    private fun safetyDir(context: Context): File = File(context.filesDir, "zip-backups").apply { mkdirs() }

    /** Newest first. Only files this store wrote. */
    private fun safetyCopies(context: Context): List<File> =
        safetyDir(context).listFiles()
            ?.filter { it.isFile && it.name.startsWith(SAFETY_PREFIX) && it.name.endsWith(".zip") }
            ?.sortedByDescending { it.name.removePrefix(SAFETY_PREFIX).removeSuffix(".zip").toLongOrNull() ?: 0L }
            .orEmpty()

    private fun saveSafetyCopy(context: Context, settings: AppSettings): Boolean =
        runCatching {
            val now = System.currentTimeMillis()
            val dir = safetyDir(context)
            val target = File(dir, "$SAFETY_PREFIX$now.zip")
            val tmp = File(dir, target.name + ".tmp")
            tmp.writeBytes(FullBackup.toBytes(build(context, settings, now)))
            check(tmp.renameTo(target)) { "rename failed" }
            safetyCopies(context).drop(KEEP_SAFETY).forEach { it.delete() }
            true
        }.getOrDefault(false)

    /** Each widget id this launcher's widget host holds, to its provider (`package/class`). */
    private fun hostProviders(context: Context): Map<Int, String?> {
        val manager = AppWidgetManager.getInstance(context)
        val ids = runCatching { AppWidgetHost(context.applicationContext, WidgetHostHolder.HOST_ID).appWidgetIds.toList() }.getOrDefault(emptyList())
        return ids.associateWith { id -> runCatching { manager.getAppWidgetInfo(id)?.provider?.flattenToString() }.getOrNull() }
    }

    private fun appVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
}
