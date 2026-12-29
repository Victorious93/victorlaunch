package com.victorious.launch.widgets

import android.app.KeyguardManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.victorious.launch.R
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.launcher.SecurityStatus
import com.victorious.launch.core.theme.FleetThemePalettes
import com.victorious.launch.launcher.HomeActivity
import com.victorious.launch.launcher.LauncherIntents
import com.victorious.launch.theme.FleetThemeResolver

/**
 * Security status on the widget page or home: whether a screen lock is set, whether Island is set
 * up, and how many apps are locked in VictorLaunch. It reads only what the phone and VictorLaunch
 * already report; no permission. A tap opens VictorLaunch's Device screen.
 */
object SecurityWidgets {
    fun updateAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, SecurityWidget::class.java))
        if (ids.isEmpty()) return
        val v = views(context)
        ids.forEach { mgr.updateAppWidget(it, v) }
    }

    private fun views(context: Context): RemoteViews {
        val secure = runCatching { context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true }.getOrDefault(false)
        val island = runCatching { com.victorious.launch.island.IslandManager(context).hasWorkProfile() }.getOrDefault(false)
        val locked = runCatching { VictorLaunchApp.instance.settings.launcherPreferences().lockedPackages.size }.getOrDefault(0)
        val copy = SecurityStatus.lines(secure, island, locked)
        val views = RemoteViews(context.packageName, R.layout.widget_device)
        views.setTextViewText(R.id.widget_title, copy.title)
        views.setTextViewText(R.id.widget_line1, copy.line1)
        views.setTextViewText(R.id.widget_line2, copy.line2)
        views.setTextViewText(R.id.widget_refresh, "")
        val palette =
            try {
                FleetThemeResolver.current(context, VictorLaunchApp.instance.settings).palette
            } catch (_: Exception) {
                FleetThemePalettes.NEON
            }
        WidgetChrome.background(views, FleetThemePalettes.parseArgb(palette.tile))
        views.setTextColor(R.id.widget_title, FleetThemePalettes.parseArgb(palette.secondary))
        views.setTextColor(R.id.widget_line1, FleetThemePalettes.parseArgb(if (copy.good) palette.primary else palette.stale))
        views.setTextColor(R.id.widget_line2, FleetThemePalettes.parseArgb(palette.muted))
        val tap =
            Intent(context, HomeActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(LauncherIntents.EXTRA_OPEN, LauncherIntents.DEVICE)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(context, 730_000, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        )
        return views
    }
}

class SecurityWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        SecurityWidgets.updateAll(context)
    }
}
