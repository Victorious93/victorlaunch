package com.victorious.launch.prefs

import android.content.Context
import com.victorious.launch.core.launcher.WidgetStyle
import com.victorious.launch.core.launcher.WidgetStyles

/**
 * The look you chose for each widget (⋮ → Customize), keyed by AppWidget id. Kept in its own
 * preferences file, apart from the launcher layout, so a widget you never touched has no entry
 * and follows the fleet theme.
 */
class WidgetStyleStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun get(widgetId: Int): WidgetStyle = WidgetStyles.decode(prefs.getString(key(widgetId), null))

    fun set(widgetId: Int, style: WidgetStyle) {
        prefs.edit().apply {
            if (style.isDefault) remove(key(widgetId)) else putString(key(widgetId), WidgetStyles.encode(style))
        }.apply()
    }

    fun clear(widgetId: Int) {
        prefs.edit().remove(key(widgetId)).apply()
    }

    /** Drops styles of widget ids that are gone, so a recycled id starts plain. */
    fun keepOnly(widgetIds: Collection<Int>) {
        val keep = widgetIds.map { key(it) }.toSet()
        val stale = prefs.all.keys.filter { it.startsWith(PREFIX) && it !in keep }
        if (stale.isEmpty()) return
        prefs.edit().apply { stale.forEach { remove(it) } }.apply()
    }

    private fun key(widgetId: Int) = "$PREFIX$widgetId"

    companion object {
        private const val PREFS = "victorlaunch_widget_styles"
        private const val PREFIX = "style_"
    }
}
