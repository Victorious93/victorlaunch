package com.victorious.launch.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import com.victorious.launch.R
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.device.DeviceCopy
import com.victorious.launch.core.device.DeviceReadings
import com.victorious.launch.core.device.DeviceWidgetCopy
import com.victorious.launch.core.device.DeviceWidgetKind
import com.victorious.launch.core.status.WidgetAccent
import com.victorious.launch.core.theme.FleetThemePalettes
import com.victorious.launch.device.DeviceSnapshotter
import com.victorious.launch.launcher.HomeActivity
import com.victorious.launch.launcher.LauncherIntents
import com.victorious.launch.theme.FleetThemeResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object DeviceWidgets {
    const val ACTION_REFRESH = "com.victorious.launch.action.DEVICE_REFRESH"
    const val INTERVAL_MS = 60_000L

    fun updateAll(context: Context, readings: DeviceReadings? = null) {
        val resolved = readings ?: runCatching { snapshot(context) }.getOrNull()
        val mgr = AppWidgetManager.getInstance(context)
        DeviceWidgetKind.entries.forEach { kind ->
            val ids = mgr.getAppWidgetIds(ComponentName(context, providerClass(kind)))
            ids.forEach { bind(context, mgr, it, kind, resolved) }
        }
        schedule(context)
    }

    fun snapshot(context: Context): DeviceReadings {
        val settings =
            try {
                VictorLaunchApp.instance.settings
            } catch (_: Exception) {
                throw IllegalStateException("app not ready")
            }
        return DeviceSnapshotter.read(context, settings)
    }

    fun bind(context: Context, mgr: AppWidgetManager, widgetId: Int, kind: DeviceWidgetKind, readings: DeviceReadings?) {
        val copy =
            if (readings != null) {
                DeviceCopy.of(kind, readings)
            } else {
                DeviceWidgetCopy(kind, title(kind), "Waiting…", "Open Settings → Device widgets", WidgetAccent.UNKNOWN)
            }
        mgr.updateAppWidget(widgetId, views(context, copy, widgetId, slotHeightDp(mgr, widgetId), readings != null))
    }

    fun views(context: Context, copy: DeviceWidgetCopy, widgetId: Int, slotHeightDp: Int = 0, hasReadings: Boolean = true): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_device)
        views.setTextViewText(R.id.widget_title, copy.title)
        var line2 = copy.line2
        var line3 = ""
        if (copy.kind == DeviceWidgetKind.RESOURCES && hasReadings) {
            val rows = DeviceCopy.resourceRows(copy, slotHeightDp)
            line2 = rows.getOrElse(1) { "" }
            line3 = rows.getOrElse(2) { "" }
        }
        views.setTextViewText(R.id.widget_line1, copy.line1)
        views.setTextViewText(R.id.widget_line2, line2)
        views.setTextViewText(R.id.widget_line3, line3)
        views.setViewVisibility(R.id.widget_line3, if (line3.isBlank()) android.view.View.GONE else android.view.View.VISIBLE)
        // A one-row slot on Home is about 64 dp tall; trim padding and text so every row fits.
        if (slotHeightDp < COMPACT_BELOW_DP) {
            val d = context.resources.displayMetrics.density
            fun px(dp: Int) = (dp * d).toInt()
            views.setViewPadding(R.id.widget_content, px(12), px(4), px(12), px(4))
            views.setTextViewTextSize(R.id.widget_title, android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            views.setTextViewTextSize(R.id.widget_refresh, android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            views.setTextViewTextSize(R.id.widget_line1, android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            views.setTextViewTextSize(R.id.widget_line2, android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        val palette =
            try {
                FleetThemeResolver.current(context, VictorLaunchApp.instance.settings).palette
            } catch (_: Exception) {
                FleetThemePalettes.NEON
            }
        val color =
            when (copy.accent) {
                WidgetAccent.OK -> FleetThemePalettes.parseArgb(palette.primary)
                WidgetAccent.STALE -> FleetThemePalettes.parseArgb(palette.stale)
                WidgetAccent.DOWN -> FleetThemePalettes.parseArgb(palette.danger)
                WidgetAccent.UNKNOWN -> FleetThemePalettes.parseArgb(palette.muted)
            }
        WidgetChrome.background(views, FleetThemePalettes.parseArgb(palette.tile))
        views.setTextColor(R.id.widget_title, FleetThemePalettes.parseArgb(palette.secondary))
        views.setTextColor(R.id.widget_line1, color)
        views.setTextColor(R.id.widget_line2, FleetThemePalettes.parseArgb(palette.muted))
        views.setTextColor(R.id.widget_line3, FleetThemePalettes.parseArgb(palette.muted))
        views.setTextColor(R.id.widget_refresh, FleetThemePalettes.parseArgb(palette.secondary))
        val open =
            PendingIntent.getActivity(
                context,
                400 + copy.kind.ordinal * 1000 + widgetId,
                Intent(context, HomeActivity::class.java)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(LauncherIntents.EXTRA_OPEN, LauncherIntents.DEVICE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        views.setOnClickPendingIntent(R.id.widget_root, open)
        val refresh =
            PendingIntent.getBroadcast(
                context,
                500 + copy.kind.ordinal * 1000 + widgetId,
                Intent(context, DeviceRefreshReceiver::class.java).setAction(ACTION_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        views.setOnClickPendingIntent(R.id.widget_refresh, refresh)
        WidgetStyler.apply(context, views, widgetId, copy.title, copy.line1, copy.line2, FleetThemePalettes.parseArgb(palette.tile), hasRefresh = true)
        return views
    }

    /** Slots shorter than this (dp) use tighter padding and smaller text. */
    const val COMPACT_BELOW_DP = 96

    /** Slot height in dp as last reported by the host; 0 when unknown (treated as a short slot). */
    fun slotHeightDp(mgr: AppWidgetManager, widgetId: Int): Int {
        val o = runCatching { mgr.getAppWidgetOptions(widgetId) }.getOrNull() ?: return 0
        val minH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        return if (minH > 0) minH else maxH
    }

    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = refreshIntent(context)
        am.setRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + INTERVAL_MS, INTERVAL_MS, pi)
    }

    fun refreshIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            42,
            Intent(context, DeviceRefreshReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun refreshAsync(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching { updateAll(app, snapshot(app)) }.onFailure { updateAll(app, null) }
        }
    }

    fun providerClass(kind: DeviceWidgetKind): Class<out AppWidgetProvider> =
        when (kind) {
            DeviceWidgetKind.INFO -> DeviceInfoWidget::class.java
            DeviceWidgetKind.ROOT -> DeviceRootWidget::class.java
            DeviceWidgetKind.RESOURCES -> DeviceResourcesWidget::class.java
        }

    private fun title(kind: DeviceWidgetKind): String =
        when (kind) {
            DeviceWidgetKind.INFO -> "Device"
            DeviceWidgetKind.ROOT -> "Root"
            DeviceWidgetKind.RESOURCES -> "Resources"
        }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

abstract class DeviceStatusWidget(private val kind: DeviceWidgetKind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { DeviceWidgets.bind(context, appWidgetManager, it, kind, null) }
        DeviceWidgets.schedule(context)
        DeviceWidgets.refreshAsync(context)
    }

    override fun onEnabled(context: Context) {
        DeviceWidgets.schedule(context)
        DeviceWidgets.refreshAsync(context)
    }

    // No onReceive override: the refresh button targets the private DeviceRefreshReceiver.

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        // The slot was resized: pick three rows or two folded rows to fit.
        DeviceWidgets.bind(context, appWidgetManager, appWidgetId, kind, null)
        DeviceWidgets.refreshAsync(context)
    }
}

class DeviceInfoWidget : DeviceStatusWidget(DeviceWidgetKind.INFO)

class DeviceRootWidget : DeviceStatusWidget(DeviceWidgetKind.ROOT)

class DeviceResourcesWidget : DeviceStatusWidget(DeviceWidgetKind.RESOURCES)

class DeviceRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DeviceWidgets.ACTION_REFRESH) return
        DeviceWidgets.refreshAsync(context)
    }
}
