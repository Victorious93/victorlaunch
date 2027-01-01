package com.victorious.launch.core.launcher

/**
 * The widget page, left of the first home page (owner's pick, 2026-12-28: "A widget page", start
 * empty). Widgets stack full width, top to bottom; each keeps its own height in rows. It is kept
 * apart from the home grid so home's pages, moves and page overview are unchanged.
 */
data class WidgetPageEntry(val widgetId: Int, val rows: Int = DEFAULT_ROWS) {
    companion object {
        const val DEFAULT_ROWS = 2
        const val MIN_ROWS = 1
        const val MAX_ROWS = 6
    }
}

object WidgetPageLayout {
    const val MAX_WIDGETS = 20

    /** Storage form "id:rows,id:rows". Broken or repeated entries are dropped. */
    fun encode(list: List<WidgetPageEntry>): String = list.joinToString(",") { "${it.widgetId}:${it.rows}" }

    fun decode(text: String?): List<WidgetPageEntry> {
        val seen = HashSet<Int>()
        return text.orEmpty().split(',').mapNotNull { part ->
            val bits = part.trim().split(':')
            val id = bits.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            if (id <= 0 || !seen.add(id)) return@mapNotNull null
            val rows = bits.getOrNull(1)?.toIntOrNull() ?: WidgetPageEntry.DEFAULT_ROWS
            WidgetPageEntry(id, rows.coerceIn(WidgetPageEntry.MIN_ROWS, WidgetPageEntry.MAX_ROWS))
        }.take(MAX_WIDGETS)
    }

    fun ids(list: List<WidgetPageEntry>): List<Int> = list.map { it.widgetId }

    /** Adds at the bottom. Unchanged when the id is already there or the page is full. */
    fun add(list: List<WidgetPageEntry>, widgetId: Int, rows: Int = WidgetPageEntry.DEFAULT_ROWS): List<WidgetPageEntry> =
        if (widgetId <= 0 || list.any { it.widgetId == widgetId } || list.size >= MAX_WIDGETS) {
            list
        } else {
            list + WidgetPageEntry(widgetId, rows.coerceIn(WidgetPageEntry.MIN_ROWS, WidgetPageEntry.MAX_ROWS))
        }

    fun canAdd(list: List<WidgetPageEntry>): Boolean = list.size < MAX_WIDGETS

    fun remove(list: List<WidgetPageEntry>, widgetId: Int): List<WidgetPageEntry> = list.filterNot { it.widgetId == widgetId }

    /** Moves one place up (-1) or down (+1); unchanged at either end. */
    fun move(list: List<WidgetPageEntry>, widgetId: Int, by: Int): List<WidgetPageEntry> {
        val i = list.indexOfFirst { it.widgetId == widgetId }
        val j = i + by
        if (i < 0 || j !in list.indices) return list
        val out = list.toMutableList()
        out[i] = list[j]
        out[j] = list[i]
        return out
    }

    /** Taller (+1) or shorter (-1), kept between [WidgetPageEntry.MIN_ROWS] and [WidgetPageEntry.MAX_ROWS]. */
    fun resize(list: List<WidgetPageEntry>, widgetId: Int, by: Int): List<WidgetPageEntry> =
        list.map {
            if (it.widgetId != widgetId) it
            else it.copy(rows = (it.rows + by).coerceIn(WidgetPageEntry.MIN_ROWS, WidgetPageEntry.MAX_ROWS))
        }
}

/**
 * A widget the empty page offers as a one-tap Add card. [packageName] null means VictorLaunch's
 * own provider. A card shows only when that provider is installed and its widget isn't on the page.
 */
data class WidgetSuggestion(
    val key: String,
    val title: String,
    val summary: String,
    val packageName: String?,
    val providerClass: String,
)

object WidgetSuggestions {
    const val PYRA_CLAW = "com.victorious.pyraclaw"
    const val BROWSER = "com.victorious.browser"
    const val VICTORBOTS = "com.victorious.bots"
    const val DROIDCOMMAND = "ai.droidcommand.app"

    val ALL: List<WidgetSuggestion> =
        listOf(
            WidgetSuggestion("pyraclaw", "Pyra Claw dashboard", "Hub status, nodes online and your next timer", PYRA_CLAW, "com.victorious.pyraclaw.widget.HubWidgetProvider"),
            WidgetSuggestion("victorlinux", "VictorLinux PC", "Your PC's last Check PC result, from Victorious Browser", BROWSER, "com.victorious.browser.victorlinux.VictorLinuxPcWidget"),
            WidgetSuggestion("droidcommand", "DroidCommand AI", "Ask, chat and quick tools", null, "com.victorious.launch.widgets.DroidCommandWidget"),
            WidgetSuggestion("routervpn", "Router VPN", "Your router's VPN, through Victorious Mesh or VictorMango", null, "com.victorious.launch.widgets.MeshVpnWidget"),
            WidgetSuggestion("security", "Security status", "Screen lock, Island and locked apps", null, "com.victorious.launch.widgets.SecurityWidget"),
            WidgetSuggestion("victorbots", "VictorBots", "Ask one of your bots from home", VICTORBOTS, "com.victorious.bots.AskWidget"),
            WidgetSuggestion("droidcommand_status", "DroidCommand status", "DroidCommand's one-line status; a tap opens Chat", DROIDCOMMAND, "ai.droidcommand.app.widget.StatusWidgetProvider"),
        )

    /**
     * Cards to show. [installed] holds (package, provider class) for every widget provider Android
     * lists that may be offered (the app filters other apps by signing pin where one exists);
     * [onPage] the providers already on the page. [selfPackage] is this build's application id.
     */
    fun available(
        installed: Set<Pair<String, String>>,
        onPage: Set<Pair<String, String>>,
        selfPackage: String,
    ): List<WidgetSuggestion> =
        ALL.filter { s ->
            val key = (s.packageName ?: selfPackage) to s.providerClass
            key in installed && key !in onPage
        }
}
