package com.victorious.launch.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context

class WidgetHostHolder(context: Context) {
    val host: AppWidgetHost = AppWidgetHost(context.applicationContext, HOST_ID)
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val packageManager = context.packageManager
    /** The look chosen for each widget; an id's entry goes when the id is freed. */
    val styles = com.victorious.launch.prefs.WidgetStyleStore(context)

    fun start() {
        host.startListening()
    }

    fun stop() {
        try {
            host.stopListening()
        } catch (_: Exception) {
        }
    }

    fun allocateId(): Int = host.allocateAppWidgetId()

    fun deleteId(id: Int) {
        try {
            host.deleteAppWidgetId(id)
        } catch (_: Exception) {
        }
        styles.clear(id)
    }

    fun providers(): List<AppWidgetProviderInfo> = manager.installedProviders

    /**
     * Deletes widget ids this host holds that nothing on home or in the dock uses. If the layout
     * can't be read, nothing is deleted.
     */
    fun releaseOrphans(settings: com.victorious.launch.prefs.AppSettings) {
        try {
            val workspace = settings.launcherPreferences().workspace
            val orphans =
                com.victorious.launch.core.launcher.WidgetStacks.orphans(
                    host.appWidgetIds.toList(),
                    workspace,
                    settings.dockWidgetId(),
                    settings.allWidgetPageIds(),
                )
            orphans.forEach { deleteId(it) }
            styles.keepOnly(host.appWidgetIds.toList())
        } catch (_: Exception) {
        }
    }

    companion object {
        const val HOST_ID = 0x564C
    }
}
