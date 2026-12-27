package com.victorious.launch.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.victorious.launch.R
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.fleet.DroidCommandQuickAction
import com.victorious.launch.core.theme.FleetThemePalettes
import com.victorious.launch.launcher.droidCommandReady
import com.victorious.launch.theme.FleetThemeResolver

/**
 * DroidCommand AI on the home screen: Chat, Toolbox, Notes, Automation and Ask. Every button goes
 * through [DroidCommandWidgetActivity], which checks DroidCommand's signature again at the tap, so
 * an app that only borrows DroidCommand's package name gets nothing.
 */
object DroidCommandWidgets {
    private val BUTTONS =
        listOf(
            R.id.dc_chat to DroidCommandQuickAction.CHAT,
            R.id.dc_toolbox to DroidCommandQuickAction.TOOLBOX,
            R.id.dc_notes to DroidCommandQuickAction.NOTES,
            R.id.dc_automation to DroidCommandQuickAction.AUTOMATION,
            R.id.dc_ask to DroidCommandQuickAction.ASK,
        )

    fun updateAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        mgr.getAppWidgetIds(ComponentName(context, DroidCommandWidget::class.java)).forEach { id ->
            mgr.updateAppWidget(id, views(context, id))
        }
    }

    private fun views(context: Context, widgetId: Int): RemoteViews {
        val ready = runCatching { droidCommandReady(context) }.getOrDefault(false)
        val views = RemoteViews(context.packageName, R.layout.widget_droidcommand)
        views.setTextViewText(R.id.widget_line1, DroidCommandQuickAction.subtitle(ready))
        val palette =
            try {
                FleetThemeResolver.current(context, VictorLaunchApp.instance.settings).palette
            } catch (_: Exception) {
                FleetThemePalettes.NEON
            }
        WidgetChrome.background(views, FleetThemePalettes.parseArgb(palette.tile))
        views.setTextColor(R.id.widget_title, FleetThemePalettes.parseArgb(palette.secondary))
        views.setTextColor(R.id.widget_line1, FleetThemePalettes.parseArgb(palette.muted))
        BUTTONS.forEachIndexed { i, (viewId, action) ->
            views.setTextViewText(viewId, if (action == DroidCommandQuickAction.AUTOMATION) "Auto" else action.label)
            views.setContentDescription(viewId, "DroidCommand ${action.label}")
            views.setTextColor(viewId, FleetThemePalettes.parseArgb(if (ready) palette.primary else palette.muted))
            views.setOnClickPendingIntent(
                viewId,
                PendingIntent.getActivity(
                    context,
                    720_000 + widgetId * 8 + i,
                    DroidCommandWidgetActivity.intent(context, action),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        return views
    }
}

class DroidCommandWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        DroidCommandWidgets.updateAll(context)
    }
}
