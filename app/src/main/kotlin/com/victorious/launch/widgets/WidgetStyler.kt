package com.victorious.launch.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.util.TypedValue
import android.widget.RemoteViews
import com.victorious.launch.R
import com.victorious.launch.core.launcher.WidgetStyle
import com.victorious.launch.core.launcher.WidgetStyles
import com.victorious.launch.prefs.WidgetStyleStore

/**
 * Applies the look chosen in ⋮ → Customize to one of VictorLaunch's own widgets, after its
 * provider has drawn it in the theme's colours. All of them share the same four text views and
 * card ([R.id.widget_title], [R.id.widget_line1], [R.id.widget_line2], [R.id.widget_refresh],
 * [R.id.widget_bg]). RemoteViews can't set a typeface, so the font goes in as a span on the text;
 * TypefaceSpan and StyleSpan survive the trip to the host.
 */
object WidgetStyler {
    // The sizes in widget_device.xml, widget_github.xml and widget_fleet_status.xml.
    private const val TITLE_SP = 13f
    private const val LINE1_SP = 14f
    private const val LINE2_SP = 12f
    private const val REFRESH_SP = 13f

    fun apply(
        context: Context,
        views: RemoteViews,
        widgetId: Int,
        title: CharSequence,
        line1: CharSequence,
        line2: CharSequence,
        themeTileArgb: Int,
        hasRefresh: Boolean = false,
    ) {
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val style = runCatching { WidgetStyleStore(context).get(widgetId) }.getOrNull() ?: return
        if (style.isDefault) return
        if (style.font.family != null || style.bold) {
            views.setTextViewText(R.id.widget_title, styled(title, style))
            views.setTextViewText(R.id.widget_line1, styled(line1, style))
            views.setTextViewText(R.id.widget_line2, styled(line2, style))
            if (hasRefresh) views.setTextViewText(R.id.widget_refresh, styled(context.getString(R.string.widget_refresh), style))
        }
        if (style.textScalePct != 100) {
            size(views, R.id.widget_title, TITLE_SP, style)
            size(views, R.id.widget_line1, LINE1_SP, style)
            size(views, R.id.widget_line2, LINE2_SP, style)
            if (hasRefresh) size(views, R.id.widget_refresh, REFRESH_SP, style)
        }
        style.titleColor?.let { c ->
            views.setTextColor(R.id.widget_title, c)
            if (hasRefresh) views.setTextColor(R.id.widget_refresh, c)
        }
        style.textColor?.let { c ->
            views.setTextColor(R.id.widget_line2, c)
            if (!style.keepStatusColor) views.setTextColor(R.id.widget_line1, c)
        }
        if (style.hasCard) WidgetChrome.background(views, WidgetStyles.cardArgb(style, themeTileArgb))
    }

    private fun size(views: RemoteViews, id: Int, baseSp: Float, style: WidgetStyle) {
        views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, WidgetStyles.scaledSp(baseSp, style.textScalePct))
    }

    private fun styled(text: CharSequence, style: WidgetStyle): CharSequence {
        if (text.isEmpty()) return text
        val out = SpannableString(text)
        style.font.family?.let { out.setSpan(TypefaceSpan(it), 0, out.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE) }
        if (style.bold) out.setSpan(StyleSpan(Typeface.BOLD), 0, out.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        return out
    }

    /** Redraws every one of VictorLaunch's own widgets, so a new look shows at once. */
    fun redrawOwn(context: Context) {
        val app = context.applicationContext
        runCatching { FleetWidgets.updateAll(app, TrayCache.load()) }
        runCatching { GitHubWidgets.updateAll(app) }
        runCatching { NetworkWidgets.updateAll(app, force = true) }
        runCatching { DeviceWidgets.refreshAsync(app) }
    }

    /** True when [widgetId] is one of VictorLaunch's own widgets, whose text can be restyled. */
    fun isOwn(context: Context, widgetId: Int): Boolean =
        runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId)?.provider?.packageName == context.packageName
        }.getOrDefault(false)
}
