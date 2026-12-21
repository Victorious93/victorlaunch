package com.victorious.launch.launcher

import androidx.compose.runtime.staticCompositionLocalOf
import com.victorious.launch.core.launcher.IconOverride
import com.victorious.launch.prefs.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Per-app icon and label edits, shared by every AppCell through [LocalIconOverrides]. */
object IconOverrideStore {
    private val _overrides = MutableStateFlow<Map<String, IconOverride>>(emptyMap())
    val overrides: StateFlow<Map<String, IconOverride>> = _overrides

    fun load(settings: AppSettings) {
        _overrides.value = settings.iconOverrides()
    }

    fun set(settings: AppSettings, packageName: String, override: IconOverride?) {
        settings.setIconOverride(packageName, override)
        _overrides.value = settings.iconOverrides()
    }
}

val LocalIconOverrides = staticCompositionLocalOf { emptyMap<String, IconOverride>() }
