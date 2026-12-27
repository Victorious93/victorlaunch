package com.victorious.launch.core.launcher

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Auto categories for drawer tabs. [AppClassifier] picks one for each app. Chip order is
 * [DrawerModel.CHIP_ORDER], not declaration order: new categories are only ever added at the end,
 * and saved names (per-app picks, backups, the app cache) are never renamed or removed.
 */
enum class AppCategory(val title: String) {
    FLEET("Fleet"),
    ARCADE("Arcade"),
    AI("AI"),
    SOCIAL("Social"),
    MEDIA("Media"),
    GAMES("Games"),
    PRODUCTIVITY("Work"),
    DEV("Dev & Security"),
    TOOLS("Tools"),
    APP_STORES("App stores"),
    MAPS("Travel"),
    READING("Learn & Read"),
    NEWS("News"),
    SHOPPING("Shopping"),
    FINANCE("Money"),
    HEALTH("Health"),
    SMART_HOME("Smart Home"),
    SYSTEM("System"),
    OTHER("Other"),
    // Added Dec 2026 (drawer category redesign).
    BROWSERS("Browsers"),
    MESSAGING("Messaging"),
    PHOTOS("Photos & Camera"),
    FILES("Files"),
}

/** A user-created drawer tab (acts as a drawer folder). */
@Serializable
data class DrawerTab(val id: String, val title: String, val packages: List<String> = emptyList())

object DrawerModel {
    fun categorize(
        packageName: String,
        androidCategory: Int? = null,
        isSystem: Boolean = false,
        label: String = "",
        fleetPackages: Set<String> = AppClassifier.FLEET_PACKAGES,
        marketPackages: Set<String> = emptySet(),
        roles: RoleHints = RoleHints.NONE,
    ): AppCategory = AppClassifier.categorize(packageName, label, androidCategory, isSystem, fleetPackages, marketPackages, roles)

    /** Categories the user picked for apps, keyed by package. Unknown names are dropped. */
    fun decodeOverrides(raw: String?): Map<String, AppCategory> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            json.decodeFromString(MapSerializer(String.serializer(), String.serializer()), raw)
                .mapNotNull { (pkg, name) -> AppCategory.entries.firstOrNull { it.name == name }?.let { pkg to it } }
                .toMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun encodeOverrides(overrides: Map<String, AppCategory>): String =
        json.encodeToString(MapSerializer(String.serializer(), String.serializer()), overrides.mapValues { it.value.name })

    /** Sets [pkg]'s category; null goes back to the automatic one. */
    fun withOverride(overrides: Map<String, AppCategory>, pkg: String, category: AppCategory?): Map<String, AppCategory> =
        if (category == null) overrides - pkg else overrides + (pkg to category)

    /** Built-in chips, left to right. */
    val CHIP_ORDER: List<AppCategory> =
        listOf(
            AppCategory.FLEET, AppCategory.ARCADE, AppCategory.AI, AppCategory.BROWSERS, AppCategory.MESSAGING,
            AppCategory.SOCIAL, AppCategory.MEDIA, AppCategory.PHOTOS, AppCategory.GAMES, AppCategory.PRODUCTIVITY,
            AppCategory.DEV, AppCategory.TOOLS, AppCategory.FILES, AppCategory.APP_STORES, AppCategory.MAPS,
            AppCategory.READING, AppCategory.NEWS, AppCategory.SHOPPING, AppCategory.FINANCE, AppCategory.HEALTH,
            AppCategory.SMART_HOME, AppCategory.SYSTEM, AppCategory.OTHER,
        )

    /** Categories that have at least one app, in [CHIP_ORDER]. */
    fun presentCategories(categories: Collection<AppCategory>): List<AppCategory> {
        val set = categories.toSet()
        return CHIP_ORDER.filter { it in set }
    }

    /**
     * Chips an app shows under: its own category, plus Fleet when it is a fleet app. A saved pick of
     * Fleet (from before Fleet became a separate membership) counts as Fleet membership.
     */
    fun chipsFor(category: AppCategory, fleetMember: Boolean): Set<AppCategory> =
        buildSet {
            add(category)
            if (fleetMember) add(AppCategory.FLEET)
        }

    /** Built-in chips with at least one app, in [CHIP_ORDER]; [apps] pairs each app's category with fleet membership. */
    fun presentChips(apps: Collection<Pair<AppCategory, Boolean>>): List<AppCategory> =
        presentCategories(apps.flatMap { (cat, fleet) -> chipsFor(cat, fleet) })

    const val NEW_APP_WINDOW_DAYS = 7
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * Keys of apps installed in the last [windowDays] days, newest first, for the drawer's New
     * chip. [installedAtMs] pairs a key with its first-install time; 0 or a time in the future
     * (a wrong clock) never counts as new.
     */
    fun recentlyInstalled(
        installedAtMs: List<Pair<String, Long>>,
        nowMs: Long,
        windowDays: Int = NEW_APP_WINDOW_DAYS,
    ): List<String> {
        val since = nowMs - windowDays * DAY_MS
        return installedAtMs
            .filter { (_, at) -> at in (since + 1)..nowMs }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinct()
    }

    fun visible(packages: List<String>, hidden: Set<String>, showHidden: Boolean): List<String> =
        if (showHidden) packages else packages.filterNot { it in hidden }

    fun toggleHidden(hidden: Set<String>, pkg: String): Set<String> = if (pkg in hidden) hidden - pkg else hidden + pkg

    const val MAX_TAB_TITLE = 30

    /** Trimmed, line breaks and runs of spaces made one space, cut to [MAX_TAB_TITLE]. */
    fun cleanTabTitle(title: String): String = title.replace(Regex("\\s+"), " ").trim().take(MAX_TAB_TITLE).trim()

    fun addTab(tabs: List<DrawerTab>, id: String, title: String): List<DrawerTab> {
        val name = cleanTabTitle(title).ifEmpty { "Tab" }
        if (tabs.any { it.id == id }) return tabs
        return tabs + DrawerTab(id, name)
    }

    fun removeTab(tabs: List<DrawerTab>, id: String): List<DrawerTab> = tabs.filterNot { it.id == id }

    fun renameTab(tabs: List<DrawerTab>, id: String, title: String): List<DrawerTab> {
        val name = cleanTabTitle(title)
        if (name.isEmpty()) return tabs
        return tabs.map { if (it.id == id) it.copy(title = name) else it }
    }

    /** Moves the tab one place left ([delta] < 0) or right in the chip row; ends stay put. */
    fun moveTab(tabs: List<DrawerTab>, id: String, delta: Int): List<DrawerTab> {
        val from = tabs.indexOfFirst { it.id == id }
        val to = from + delta.coerceIn(-1, 1)
        if (from < 0 || delta == 0 || to !in tabs.indices) return tabs
        val out = tabs.toMutableList()
        out[from] = tabs[to]
        out[to] = tabs[from]
        return out
    }

    fun toggleMembership(tabs: List<DrawerTab>, id: String, pkg: String): List<DrawerTab> =
        tabs.map { tab ->
            if (tab.id != id) tab
            else if (pkg in tab.packages) tab.copy(packages = tab.packages - pkg)
            else tab.copy(packages = tab.packages + pkg)
        }

    private val json = Json { ignoreUnknownKeys = true }

    fun encodeTabs(tabs: List<DrawerTab>): String = json.encodeToString(ListSerializer(DrawerTab.serializer()), tabs)

    fun decodeTabs(raw: String?): List<DrawerTab> =
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            try {
                json.decodeFromString(ListSerializer(DrawerTab.serializer()), raw)
            } catch (_: Exception) {
                emptyList()
            }
        }
}
