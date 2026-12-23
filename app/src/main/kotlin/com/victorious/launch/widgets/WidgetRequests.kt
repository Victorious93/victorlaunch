package com.victorious.launch.widgets

import android.content.ComponentName
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * A widget the user asked to put on the home screen from Settings. The home screen picks it up,
 * binds it the same way as its own widget picker (Android may ask once) and places it.
 */
object WidgetRequests {
    var pending by mutableStateOf<ComponentName?>(null)
}
