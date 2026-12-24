package com.victorious.launch.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.victorious.launch.R
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.status.WidgetAccent
import com.victorious.launch.core.theme.FleetThemePalettes
import com.victorious.launch.launcher.HomeActivity
import com.victorious.launch.launcher.LauncherIntents
import com.victorious.launch.network.NetworkWidgetCopy
import com.victorious.launch.network.NetworkWidgetText
import com.victorious.launch.theme.FleetThemeResolver

/**
 * Network Monitor on the home screen: network type, signal and the latest alert. It only shows
 * what the monitor already read on this phone; it reads nothing itself and uses no network.
 */
object NetworkWidgets {
    @Volatile private var last: NetworkWidgetText? = null

    fun updateAll(context: Context, force: Boolean = false) {
        val text =
            runCatching {
                val app = VictorLaunchApp.instance
                NetworkWidgetCopy.of(
                    app.settings.isNetworkMonitorEnabled(),
                    app.network.latestSample(),
                    app.network.latestAlerts().lastOrNull(),
                    System.currentTimeMillis(),
                )
            }.getOrElse { NetworkWidgetCopy.of(false, null, null, 0L) }
        if (!force && text == last) return
        last = text
        val mgr = AppWidgetManager.getInstance(context)
        mgr.getAppWidgetIds(ComponentName(context, NetworkWidget::class.java)).forEach { id ->
            mgr.updateAppWidget(id, views(context, text, id))
        }
    }

    private fun views(context: Context, text: NetworkWidgetText, widgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_device)
        views.setTextViewText(R.id.widget_title, text.title)
        views.setTextViewText(R.id.widget_line1, text.line1)
        views.setTextViewText(R.id.widget_line2, text.line2)
        val palette =
            try {
                FleetThemeResolver.current(context, VictorLaunchApp.instance.settings).palette
            } catch (_: Exception) {
                FleetThemePalettes.NEON
            }
        val color =
            when (text.accent) {
                WidgetAccent.OK -> FleetThemePalettes.parseArgb(palette.primary)
                WidgetAccent.STALE -> FleetThemePalettes.parseArgb(palette.stale)
                WidgetAccent.DOWN -> FleetThemePalettes.parseArgb(palette.danger)
                WidgetAccent.UNKNOWN -> FleetThemePalettes.parseArgb(palette.muted)
            }
        WidgetChrome.background(views, FleetThemePalettes.parseArgb(palette.tile))
        views.setTextColor(R.id.widget_title, FleetThemePalettes.parseArgb(palette.secondary))
        views.setTextColor(R.id.widget_line1, color)
        views.setTextColor(R.id.widget_line2, FleetThemePalettes.parseArgb(palette.muted))
        views.setTextColor(R.id.widget_refresh, FleetThemePalettes.parseArgb(palette.secondary))
        val open =
            PendingIntent.getActivity(
                context,
                700_000 + widgetId,
                Intent(context, HomeActivity::class.java)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(LauncherIntents.EXTRA_OPEN, LauncherIntents.NETWORK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        views.setOnClickPendingIntent(R.id.widget_root, open)
        views.setOnClickPendingIntent(R.id.widget_refresh, open)
        WidgetStyler.apply(context, views, widgetId, text.title, text.line1, text.line2, FleetThemePalettes.parseArgb(palette.tile), hasRefresh = true)
        return views
    }
}

class NetworkWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        NetworkWidgets.updateAll(context, force = true)
    }
}
