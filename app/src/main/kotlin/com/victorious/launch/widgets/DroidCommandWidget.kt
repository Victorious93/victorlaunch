package com.victorious.launch.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import com.victorious.launch.R
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.addons.AddOnRuntime
import com.victorious.launch.core.addons.AddOnId
import com.victorious.launch.core.fleet.DroidCommandQuickAction
import com.victorious.launch.core.fleet.DroidCommandWidgetCopy
import com.victorious.launch.core.fleet.DroidCommandWidgetCopy.State
import com.victorious.launch.core.fleet.FleetCapabilities
import com.victorious.launch.core.fleet.FleetFeature
import com.victorious.launch.core.theme.FleetPalette
import com.victorious.launch.core.theme.FleetThemePalettes
import com.victorious.launch.fleet.FleetCapabilityResolver
import com.victorious.launch.launcher.HomeActivity
import com.victorious.launch.launcher.LauncherIntents
import com.victorious.launch.theme.FleetThemeResolver

/**
 * DroidCommand AI on the home screen. Ready, it shows an Ask box and Chat, Toolbox, Notes and
 * Automate (Chat and Toolbox only when one row tall). Every button goes through
 * [DroidCommandWidgetActivity], which checks DroidCommand's signature again at the tap, so an app
 * that only borrows DroidCommand's package name gets nothing. When DroidCommand is missing or its
 * add-on is off, the widget shows one card with one button: Get it opens the Fleet page, Turn on
 * opens Settings at Add-ons. Nothing switches on by itself.
 */
object DroidCommandWidgets {
    private data class Button(val action: DroidCommandQuickAction, val root: Int, val icon: Int, val label: Int?)

    private val FULL =
        listOf(
            Button(DroidCommandQuickAction.CHAT, R.id.dc_chat, R.id.dc_chat_icon, R.id.dc_chat_label),
            Button(DroidCommandQuickAction.TOOLBOX, R.id.dc_toolbox, R.id.dc_toolbox_icon, R.id.dc_toolbox_label),
            Button(DroidCommandQuickAction.NOTES, R.id.dc_notes, R.id.dc_notes_icon, R.id.dc_notes_label),
            Button(DroidCommandQuickAction.AUTOMATION, R.id.dc_automation, R.id.dc_automation_icon, R.id.dc_automation_label),
        )
    private val COMPACT =
        listOf(
            Button(DroidCommandQuickAction.CHAT, R.id.dc_chat, R.id.dc_chat_icon, null),
            Button(DroidCommandQuickAction.TOOLBOX, R.id.dc_toolbox, R.id.dc_toolbox_icon, null),
        )

    /** The card is kept nearly solid so its text stays readable over any wallpaper. */
    private const val MIN_CARD_ALPHA = 0xF0

    fun updateAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        mgr.getAppWidgetIds(ComponentName(context, DroidCommandWidget::class.java)).forEach { id ->
            update(context, mgr, id)
        }
    }

    fun update(context: Context, mgr: AppWidgetManager, widgetId: Int) {
        mgr.updateAppWidget(widgetId, views(context, mgr, widgetId))
    }

    private fun state(context: Context): State {
        val installed =
            runCatching {
                FleetCapabilityResolver.handoffPackage(context, FleetFeature.ASSISTANT) == FleetCapabilities.DROIDCOMMAND
            }.getOrDefault(false)
        val on = runCatching { AddOnRuntime.isOn(context, AddOnId.ASSISTANT) }.getOrDefault(false)
        return DroidCommandWidgetCopy.state(installed, on)
    }

    private fun palette(context: Context): FleetPalette =
        try {
            FleetThemeResolver.current(context, VictorLaunchApp.instance.settings).palette
        } catch (_: Exception) {
            FleetThemePalettes.NEON
        }

    private fun views(context: Context, mgr: AppWidgetManager, widgetId: Int): RemoteViews {
        val palette = palette(context)
        val state = state(context)
        if (state != State.READY) return fixCard(context, widgetId, state, palette)
        val full = ready(context, widgetId, palette, compact = false)
        val small = ready(context, widgetId, palette, compact = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // The launcher picks the layout that fits as the widget is resized.
            return RemoteViews(
                mapOf(
                    SizeF(180f, 70f) to small,
                    SizeF(180f, DroidCommandWidgetCopy.COMPACT_BELOW_DP.toFloat()) to full,
                ),
            )
        }
        val opts: Bundle? = runCatching { mgr.getAppWidgetOptions(widgetId) }.getOrNull()
        val height = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
        return if (DroidCommandWidgetCopy.compact(height)) small else full
    }

    private fun ready(context: Context, widgetId: Int, palette: FleetPalette, compact: Boolean): RemoteViews {
        val views = RemoteViews(context.packageName, if (compact) R.layout.widget_droidcommand_small else R.layout.widget_droidcommand)
        card(views, palette, accent = palette.secondary)
        views.setInt(R.id.dc_badge_icon, "setColorFilter", opaque(palette.secondary))
        val primary = opaque(palette.primary)
        val text = opaque(palette.onBackground)
        val muted = opaque(palette.muted)
        if (!compact) {
            views.setTextColor(R.id.widget_title, text)
            views.setTextViewText(R.id.dc_status, "● " + DroidCommandWidgetCopy.statusLine(State.READY))
            views.setTextColor(R.id.dc_status, primary)
        }
        views.setTextViewText(R.id.dc_ask_text, if (compact) DroidCommandWidgetCopy.ASK_HINT_SHORT else DroidCommandWidgetCopy.ASK_HINT)
        views.setTextColor(R.id.dc_ask_text, muted)
        views.setInt(R.id.dc_ask_icon, "setColorFilter", muted)
        views.setContentDescription(R.id.dc_ask, "Ask DroidCommand")
        views.setOnClickPendingIntent(R.id.dc_ask, actionIntent(context, widgetId, DroidCommandQuickAction.ASK))
        (if (compact) COMPACT else FULL).forEach { b ->
            views.setInt(b.icon, "setColorFilter", primary)
            b.label?.let {
                views.setTextViewText(it, DroidCommandWidgetCopy.buttonLabel(b.action))
                views.setTextColor(it, text)
            }
            views.setContentDescription(b.root, "DroidCommand ${b.action.label}")
            views.setOnClickPendingIntent(b.root, actionIntent(context, widgetId, b.action))
        }
        return views
    }

    private fun fixCard(context: Context, widgetId: Int, state: State, palette: FleetPalette): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_droidcommand_fix)
        val notInstalled = state == State.NOT_INSTALLED
        val accent = if (notInstalled) palette.stale else palette.muted
        card(views, palette, accent = accent)
        views.setImageViewResource(R.id.dc_badge_icon, if (notInstalled) R.drawable.ic_dc_download else R.drawable.ic_dc_toggle)
        views.setInt(R.id.dc_badge_icon, "setColorFilter", opaque(accent))
        views.setTextColor(R.id.widget_title, opaque(palette.onBackground))
        views.setTextViewText(R.id.dc_status, DroidCommandWidgetCopy.statusLine(state))
        views.setTextColor(R.id.dc_status, opaque(palette.muted))
        val label = DroidCommandWidgetCopy.fixButton(state).orEmpty()
        views.setTextViewText(R.id.dc_fix, label)
        if (notInstalled) {
            views.setInt(R.id.dc_fix, "setBackgroundResource", R.drawable.dc_fix_filled)
            views.setTextColor(R.id.dc_fix, opaque(palette.background))
        } else {
            views.setInt(R.id.dc_fix, "setBackgroundResource", R.drawable.dc_fix_outline)
            views.setTextColor(R.id.dc_fix, opaque(palette.primary))
        }
        val target = if (notInstalled) LauncherIntents.FLEET else LauncherIntents.ADD_ONS
        val open =
            PendingIntent.getActivity(
                context,
                720_000 + widgetId * 8 + 7,
                Intent(context, HomeActivity::class.java)
                    .setAction("com.victorious.launch.DROIDCOMMAND_WIDGET.FIX." + target)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(LauncherIntents.EXTRA_OPEN, target),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        views.setContentDescription(R.id.dc_fix, if (notInstalled) "Get DroidCommand AI from the Fleet page" else "Turn on the DroidCommand add-on")
        views.setOnClickPendingIntent(R.id.dc_fix, open)
        views.setOnClickPendingIntent(R.id.widget_root, open)
        return views
    }

    private fun card(views: RemoteViews, palette: FleetPalette, accent: String) {
        val tile = FleetThemePalettes.parseArgb(palette.tile)
        val alpha = maxOf((tile ushr 24) and 0xFF, MIN_CARD_ALPHA)
        WidgetChrome.background(views, (tile and 0x00FFFFFF) or (alpha shl 24))
        views.setInt(R.id.dc_badge_bg, "setColorFilter", opaque(accent))
        views.setInt(R.id.dc_badge_bg, "setImageAlpha", 0x29)
    }

    private fun opaque(color: String): Int = FleetThemePalettes.parseArgb(color) or (0xFF shl 24)

    private fun actionIntent(context: Context, widgetId: Int, action: DroidCommandQuickAction): PendingIntent =
        PendingIntent.getActivity(
            context,
            720_000 + widgetId * 8 + action.ordinal,
            DroidCommandWidgetActivity.intent(context, action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

class DroidCommandWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        DroidCommandWidgets.updateAll(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        DroidCommandWidgets.update(context, appWidgetManager, appWidgetId)
    }
}
