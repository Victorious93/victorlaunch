package com.victorious.launch.core.settings

/** The pages of the Settings hub, in the order the hub lists them. */
enum class SettingsPage(val title: String, val summary: String, val group: String) {
    LOOK("Look & feel", "Theme, icon style, dark mode schedule, At a Glance", "Personalize"),
    HOME("Home screen", "Gestures, dock, icons, icon packs, badges", "Personalize"),
    SEARCH("Search", "Web search, your shortcuts, contacts, ranking", "Personalize"),
    FLEET("Fleet", "Install and update apps, DroidCommand AI, sharing", "Fleet & accounts"),
    ACCOUNTS("Accounts & widgets", "GitHub, device widgets", "Fleet & accounts"),
    ADDONS("Add-ons", "Switch extras on or off, each with its widget and settings", "Fleet & accounts"),
    PRIVACY("Privacy & security", "Locked and hidden apps, Island", "Safety & power"),
    POWER("Power tools", "Low battery alert, Shizuku, Network Monitor, Mods, URL Tools", "Safety & power"),
    SYSTEM("Setup & backup", "Setup guide, default Home app, backup", "This phone"),
    HELP("Help", "The manual", "This phone"),
}

/** One block of settings: the title the code uses, where it lives, what it shows and extra search words. */
data class SettingsSection(
    val key: String,
    val page: SettingsPage,
    val title: String,
    val keywords: List<String> = emptyList(),
)

object SettingsCatalog {
    val SECTIONS: List<SettingsSection> =
        listOf(
            SettingsSection("Fleet theme", SettingsPage.LOOK, "Theme", listOf("color", "colour", "palette", "neon", "dark", "light", "material you", "icons", "monochrome", "tinted", "schedule")),
            SettingsSection("At a Glance", SettingsPage.LOOK, "At a Glance", listOf("date", "alarm", "calendar", "battery", "strip")),
            SettingsSection("Home (Lawnchair lineage)", SettingsPage.HOME, "Home screen, dock & icons", listOf("gestures", "swipe", "dock", "icon pack", "grid", "lawnchair")),
            SettingsSection("Notification badges", SettingsPage.HOME, "Notification badges", listOf("dots", "counts", "notifications")),
            SettingsSection("Search", SettingsPage.SEARCH, "Search", listOf("web", "engine", "google", "duckduckgo", "calculator", "shortcuts", "rank")),
            SettingsSection("Contacts in search", SettingsPage.SEARCH, "Contacts in search", listOf("people", "phone")),
            SettingsSection("Fleet apps", SettingsPage.FLEET, "Install / Update fleet apps", listOf("download", "update", "install", "feed", "apk", "store")),
            SettingsSection("Pair controller", SettingsPage.FLEET, "Pair DroidCommand AI", listOf("controller", "droidcommand", "pairing", "status tray")),
            SettingsSection("DroidCommand AI full control", SettingsPage.FLEET, "DroidCommand AI full control", listOf("controller", "bridge", "remote")),
            SettingsSection("External control (other peers)", SettingsPage.FLEET, "External control", listOf("peers", "bridge", "remote")),
            SettingsSection("Share targets", SettingsPage.FLEET, "Share targets", listOf("share", "direct share", "trust")),
            SettingsSection("Add-ons", SettingsPage.ADDONS, "Add-ons", listOf("plugin", "plug-in", "module", "extension", "widget", "assistant", "pyra claw", "vpn", "network monitor")),
            SettingsSection("GitHub widgets", SettingsPage.ACCOUNTS, "GitHub", listOf("account", "sign in", "pull requests", "actions", "releases", "widget")),
            SettingsSection("Device widgets", SettingsPage.ACCOUNTS, "Device widgets", listOf("widget", "cpu", "ram", "battery", "root", "thermal")),
            SettingsSection("Lockdown", SettingsPage.PRIVACY, "Locked and hidden apps", listOf("lock", "hide", "hidden", "biometric", "fingerprint", "privacy")),
            SettingsSection("Guest mode", SettingsPage.PRIVACY, "Guest mode", listOf("guest", "kids", "child", "borrow", "allowlist", "profile")),
            SettingsSection("Island", SettingsPage.PRIVACY, "Island (work profile)", listOf("work profile", "clone", "freeze")),
            SettingsSection("Low battery alert", SettingsPage.POWER, "Low battery alert", listOf("battery", "low", "percent", "reminder", "charge", "notification")),
            SettingsSection("Shizuku (elevated, optional)", SettingsPage.POWER, "Shizuku", listOf("adb", "root", "elevated", "privileged")),
            SettingsSection("Network Monitor", SettingsPage.POWER, "Network Monitor", listOf("2g", "lte", "signal", "cell", "radio")),
            SettingsSection("Mods", SettingsPage.POWER, "Mods", listOf("lsposed", "lspatch", "xposed", "mmrl", "geto")),
            SettingsSection("Settings per app", SettingsPage.POWER, "Settings per app", listOf("geto", "developer options", "usb debugging", "animation", "banking", "per app", "stay awake")),
            SettingsSection("URL Tools", SettingsPage.POWER, "URL Tools", listOf("link", "virustotal", "shorten", "expand", "qr")),
            SettingsSection("Setup guide", SettingsPage.SYSTEM, "Setup guide", listOf("first run", "permissions", "start")),
            SettingsSection("Default launcher", SettingsPage.SYSTEM, "Default Home app", listOf("default", "home app", "launcher")),
            SettingsSection("Backup", SettingsPage.SYSTEM, "Backup", listOf("export", "import", "restore", "save", "zip", "undo")),
            SettingsSection("VictorSpaces recovery", SettingsPage.SYSTEM, "VictorSpaces recovery", listOf("spaces", "layout", "export", "import", "restore", "last working", "safe mode", "recovery")),
            SettingsSection("Update VictorLaunch", SettingsPage.SYSTEM, "Update VictorLaunch", listOf("update", "self update", "check for updates", "new version", "upgrade")),
            SettingsSection("Help", SettingsPage.HELP, "Help", listOf("manual", "guide", "docs")),
        )

    private val byKey = SECTIONS.associateBy { it.key }

    /** The section a block of code belongs to. A block not in the list lands in Help, so it is never lost. */
    fun section(key: String): SettingsSection = byKey[key] ?: SettingsSection(key, SettingsPage.HELP, key)

    fun sections(page: SettingsPage): List<SettingsSection> = SECTIONS.filter { it.page == page }

    /** True when every word typed is found in the section's title, page or search words. */
    fun matches(section: SettingsSection, query: String): Boolean {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        val haystack =
            (listOf(section.title, section.key, section.page.title, section.page.summary) + section.keywords)
                .joinToString(" ")
                .lowercase()
        return words.all { it in haystack }
    }

    /** Whether a section shows: on its own page, or in search results while something is typed. */
    fun shows(section: SettingsSection, page: SettingsPage?, query: String): Boolean =
        if (query.isNotBlank()) matches(section, query) else page == section.page

    /** Pages in hub order, grouped under their group labels. */
    fun groups(): List<Pair<String, List<SettingsPage>>> =
        SettingsPage.entries.groupBy { it.group }.toList()
}
