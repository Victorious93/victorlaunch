package com.victorious.launch.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.RemoteViews
import com.victorious.launch.R
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.fleet.PcInput
import com.victorious.launch.core.theme.FleetThemePalettes
import com.victorious.launch.launcher.HomeActivity
import com.victorious.launch.launcher.LauncherIntents
import com.victorious.launch.theme.FleetThemeResolver

/**
 * "PC keyboard & mouse" on the home screen. With Victorious Keyboard installed, a tap opens its
 * Bluetooth keyboard-and-mouse screen when the keyboard declares one, else its USB screen; without
 * the keyboard, a tap opens fleet Install / Update.
 */
object PcInputWidgets {
    fun installedKeyboard(context: Context): String? =
        PcInput.keyboardPackage(
            PcInput.KEYBOARD_PACKAGES.filter { pkg ->
                try {
                    context.packageManager.getApplicationInfo(pkg, 0).enabled
                } catch (_: PackageManager.NameNotFoundException) {
                    false
                }
            }.toSet(),
        )

    /** True when that keyboard package declares its Bluetooth mode (a boolean manifest flag). */
    private fun hasBluetoothMode(context: Context, pkg: String): Boolean =
        try {
            context.packageManager.getApplicationInfo(pkg, PackageManager.GET_META_DATA)
                .metaData?.getBoolean(PcInput.BLUETOOTH_FEATURE_FLAG, false) == true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    /** The keyboard's deep link, only to the installed keyboard package; null if it can't open. */
    fun keyboardIntent(context: Context): Intent? {
        val pkg = installedKeyboard(context) ?: return null
        val intent =
            Intent(Intent.ACTION_VIEW, Uri.parse(PcInput.deepLink(hasBluetoothMode(context, pkg))))
                .setPackage(pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return intent.takeIf { it.resolveActivity(context.packageManager) != null }
    }

    fun updateAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        mgr.getAppWidgetIds(ComponentName(context, PcInputWidget::class.java)).forEach { id ->
            mgr.updateAppWidget(id, views(context, id))
        }
    }

    private fun views(context: Context, widgetId: Int): RemoteViews {
        val open = keyboardIntent(context)
        val copy = PcInput.copy(keyboardInstalled = open != null)
        val views = RemoteViews(context.packageName, R.layout.widget_device)
        views.setTextViewText(R.id.widget_title, copy.title)
        views.setTextViewText(R.id.widget_line1, copy.line1)
        views.setTextViewText(R.id.widget_line2, copy.line2)
        val palette =
            try {
                FleetThemeResolver.current(context, VictorLaunchApp.instance.settings).palette
            } catch (_: Exception) {
                FleetThemePalettes.NEON
            }
        WidgetChrome.background(views, FleetThemePalettes.parseArgb(palette.tile))
        views.setTextColor(R.id.widget_title, FleetThemePalettes.parseArgb(palette.secondary))
        views.setTextColor(R.id.widget_line1, FleetThemePalettes.parseArgb(if (open != null) palette.primary else palette.muted))
        views.setTextColor(R.id.widget_line2, FleetThemePalettes.parseArgb(palette.muted))
        views.setTextViewText(R.id.widget_refresh, "")
        val tap =
            open
                ?: Intent(context, HomeActivity::class.java)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(LauncherIntents.EXTRA_OPEN, LauncherIntents.FLEET)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(context, 710_000 + widgetId, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        )
        return views
    }
}

class PcInputWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        PcInputWidgets.updateAll(context)
    }
}
