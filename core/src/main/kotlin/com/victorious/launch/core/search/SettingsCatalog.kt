package com.victorious.launch.core.search

import com.victorious.launch.core.launcher.AppSearch
import com.victorious.launch.core.launcher.SearchableApp

/**
 * System settings pages in drawer search, Sesame style: "wifi", "bluetooth", "dnd" or "dev"
 * offer the matching Settings screen. [action] is a public android.provider.Settings action
 * string; the app hides a row when no activity on the phone answers it.
 */
data class SettingsPage(
    val action: String,
    val title: String,
    val keywords: List<String> = emptyList(),
    val minSdk: Int = 1,
)

object SettingsCatalog {
    const val DEFAULT_LIMIT = 3
    const val MIN_QUERY = 2

    val PAGES: List<SettingsPage> =
        listOf(
            SettingsPage("android.settings.WIFI_SETTINGS", "Wi-Fi", listOf("wifi", "wlan", "wireless", "network", "ssid")),
            SettingsPage("android.settings.BLUETOOTH_SETTINGS", "Bluetooth", listOf("bt", "pair", "headset", "earbuds")),
            SettingsPage("android.settings.AIRPLANE_MODE_SETTINGS", "Airplane mode", listOf("flight", "plane")),
            SettingsPage("android.settings.WIRELESS_SETTINGS", "Network and internet", listOf("hotspot", "tethering", "internet")),
            SettingsPage("android.settings.DATA_ROAMING_SETTINGS", "Mobile network", listOf("roaming", "cellular", "sim", "apn", "mobile data")),
            SettingsPage("android.settings.DATA_USAGE_SETTINGS", "Data usage", listOf("data saver", "mobile data usage"), minSdk = 28),
            SettingsPage("android.settings.VPN_SETTINGS", "VPN", listOf("vpn", "always-on")),
            SettingsPage("android.settings.NFC_SETTINGS", "NFC", listOf("tap to pay", "contactless")),
            SettingsPage("android.settings.CAST_SETTINGS", "Cast", listOf("screen cast", "mirror", "chromecast")),
            SettingsPage("android.settings.DISPLAY_SETTINGS", "Display", listOf("brightness", "screen", "dark theme", "font size")),
            SettingsPage("android.settings.NIGHT_DISPLAY_SETTINGS", "Night Light", listOf("blue light", "eye comfort", "night mode"), minSdk = 26),
            SettingsPage("android.settings.SOUND_SETTINGS", "Sound and vibration", listOf("volume", "ringtone", "vibrate", "vibration")),
            SettingsPage("android.settings.ZEN_MODE_SETTINGS", "Do Not Disturb", listOf("dnd", "silent", "focus", "quiet")),
            SettingsPage("android.settings.BATTERY_SAVER_SETTINGS", "Battery saver", listOf("battery", "power saving"), minSdk = 22),
            SettingsPage("android.intent.action.POWER_USAGE_SUMMARY", "Battery usage", listOf("battery", "drain", "power")),
            SettingsPage("android.settings.LOCATION_SOURCE_SETTINGS", "Location", listOf("gps", "location services")),
            SettingsPage("android.settings.SECURITY_SETTINGS", "Security and screen lock", listOf("lock", "pin", "password", "fingerprint", "face unlock")),
            SettingsPage("android.settings.PRIVACY_SETTINGS", "Privacy", listOf("permissions", "permission manager")),
            SettingsPage("android.settings.MANAGE_APPLICATIONS_SETTINGS", "Apps", listOf("applications", "app info", "uninstall")),
            SettingsPage("android.settings.MANAGE_DEFAULT_APPS_SETTINGS", "Default apps", listOf("browser", "sms app", "dialer", "assistant"), minSdk = 24),
            SettingsPage("android.settings.HOME_SETTINGS", "Default home app", listOf("launcher", "home screen")),
            SettingsPage("android.settings.USAGE_ACCESS_SETTINGS", "Usage access", listOf("usage stats")),
            SettingsPage("android.settings.APPLICATION_DEVELOPMENT_SETTINGS", "Developer options", listOf("dev", "usb debugging", "adb", "animation scale")),
            SettingsPage("android.settings.INTERNAL_STORAGE_SETTINGS", "Storage", listOf("space", "disk", "free up")),
            SettingsPage("android.settings.ACCESSIBILITY_SETTINGS", "Accessibility", listOf("talkback", "a11y")),
            SettingsPage("android.settings.LOCALE_SETTINGS", "Language", listOf("locale", "region")),
            SettingsPage("android.settings.INPUT_METHOD_SETTINGS", "Keyboards", listOf("keyboard", "input method", "ime")),
            SettingsPage("android.settings.DATE_SETTINGS", "Date and time", listOf("clock", "time zone", "timezone")),
            SettingsPage("android.settings.SYNC_SETTINGS", "Accounts", listOf("sync", "google account")),
            SettingsPage("android.settings.DEVICE_INFO_SETTINGS", "About phone", listOf("android version", "build number", "imei", "model")),
            SettingsPage("android.settings.SETTINGS", "All settings", listOf("settings", "system settings")),
        )

    fun score(p: SettingsPage, query: String): Int {
        val q = query.trim()
        if (q.length < MIN_QUERY) return 0
        fun s(text: String) = AppSearch.score(SearchableApp("", text), q)
        val title = s(p.title)
        val words = p.keywords.maxOfOrNull { (s(it) - 60).coerceAtLeast(0) } ?: 0
        return maxOf(title, words)
    }

    /** Pages for [query], best first; [available] filters out actions the phone can't open. */
    fun search(
        query: String,
        sdk: Int,
        limit: Int = DEFAULT_LIMIT,
        available: (String) -> Boolean = { true },
    ): List<SettingsPage> =
        PAGES.asSequence()
            .filter { sdk >= it.minSdk }
            .map { it to score(it, query) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<SettingsPage, Int>> { it.second }.thenBy { it.first.title })
            .map { it.first }
            .filter { available(it.action) }
            .take(limit)
            .toList()
}
