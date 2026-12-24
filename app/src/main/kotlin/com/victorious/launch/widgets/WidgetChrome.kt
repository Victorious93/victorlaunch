package com.victorious.launch.widgets

import android.widget.RemoteViews
import com.victorious.launch.R

/** The rounded card behind every VictorLaunch widget, in the theme's tile colour and opacity. */
object WidgetChrome {
    fun background(views: RemoteViews, argb: Int) {
        views.setInt(R.id.widget_bg, "setColorFilter", argb or (0xFF shl 24))
        views.setInt(R.id.widget_bg, "setImageAlpha", (argb ushr 24) and 0xFF)
    }
}
