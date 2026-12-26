package com.victorious.launch.core.launcher

/**
 * Dock, icon and grid customization. Pure data + clamping so the UI and the
 * prefs layer agree on limits. Home columns stay in the existing `grid` pref
 * (3..6, shared with layout.set and backups); everything else lives here.
 */
data class HomeLayoutConfig(
    val dockIcons: Int = 5,
    val dockRows: Int = 1,
    /** Number of swipeable dock pages (1 = single page, no swipe). */
    val dockPages: Int = 1,
    /** Dock hidden behind a handle; swipe up on it to reveal. */
    val dockSwipeUp: Boolean = false,
    /** Icon size in percent of the default (52dp home / 44dp dock). */
    val iconScalePct: Int = 100,
    val showLabels: Boolean = true,
    val labelSizeSp: Int = 11,
    val homeRows: Int = WorkspacePages.DEFAULT_ROWS,
    val drawerColumns: Int = 4,
    /** Rows of the drawer visible per screen height (sets cell height). */
    val drawerRows: Int = 6,
    /** Dock panel behind the icons (Lawnchair 15 style). Off shows icons on the wallpaper. */
    val dockBackground: Boolean = true,
    /** Dock panel corner radius in dp. */
    val dockRadiusDp: Int = 28,
    /** Dock panel opacity in percent. */
    val dockOpacityPct: Int = 100,
    /** Labels under dock icons; also needs [showLabels]. */
    val dockLabels: Boolean = true,
    /** Height of the optional dock widget, in dp. */
    val dockWidgetDp: Int = 96,
    /** Outline of app icons on home, dock and drawer. */
    val iconShape: IconShape = IconShape.DEFAULT,
    /** How home pages move between swipes. */
    val scrollEffect: ScrollEffect = ScrollEffect.DEFAULT,
    /** Swiping past the last home page goes to the first one. */
    val infiniteScroll: Boolean = false,
    /**
     * Home layout locked (Nova's "lock desktop"): no adding, removing or rearranging on home or
     * in the dock until it is unlocked in Settings. Launching and opening folders still work.
     */
    val layoutLocked: Boolean = false,
    /** One row of your most opened apps at the top of the drawer. */
    val drawerMostUsed: Boolean = true,
    /** A to Z bar beside the drawer list, with a letter bubble while you drag. */
    val drawerFastScroll: Boolean = true,
    /** Open the drawer where you left it, instead of at the top. */
    val drawerRememberPosition: Boolean = false,
    /** Close the drawer once an app opens from it. */
    val drawerCloseAfterLaunch: Boolean = false,
    /** A search bar above the dock: search, voice, assistant, app store and today's date. */
    val homeSearchBar: Boolean = true,
    /** Hide the status bar while VictorLaunch is in front (a swipe from the top still shows it). */
    val hideStatusBar: Boolean = false,
    /** Dark status bar icons, for light wallpapers. */
    val darkStatusIcons: Boolean = false,
    /** The wallpaper moves a little as you swipe between home pages. */
    val wallpaperScroll: Boolean = false,
    /** How apps open from home, the dock and the drawer. */
    val openAnimation: OpenAnimation = OpenAnimation.DEFAULT,
    /** How folders on home preview their apps. */
    val folderStyle: FolderStyle = FolderStyle.DEFAULT,
    /** The shape behind a folder on home. */
    val folderShape: FolderShape = FolderShape.DEFAULT,
    /** Home page you start on and Home goes back to, counted from 0 (pager page 1). */
    val mainPage: Int = 0,
    /** Empty home pages kept after the last page that holds anything (Page overview → Add page). */
    val extraPages: Int = 0,
) {
    /** Whether dock icons show labels: the global switch and the dock's own. */
    val dockLabelsShown: Boolean get() = showLabels && dockLabels

    /** Number of apps that fit on one dock page. */
    val dockPageCapacity: Int get() = dockIcons * dockRows

    /** Total number of apps the dock holds across all swipeable pages. */
    val dockCapacity: Int get() = dockIcons * dockRows * dockPages

    fun clamped(): HomeLayoutConfig =
        copy(
            dockIcons = dockIcons.coerceIn(DOCK_ICONS),
            dockRows = dockRows.coerceIn(DOCK_ROWS),
            dockPages = dockPages.coerceIn(DOCK_PAGES),
            iconScalePct = iconScalePct.coerceIn(ICON_SCALE),
            labelSizeSp = labelSizeSp.coerceIn(LABEL_SP),
            homeRows = homeRows.coerceIn(HOME_ROWS),
            drawerColumns = drawerColumns.coerceIn(DRAWER_COLUMNS),
            drawerRows = drawerRows.coerceIn(DRAWER_ROWS),
            dockRadiusDp = dockRadiusDp.coerceIn(DOCK_RADIUS),
            dockOpacityPct = dockOpacityPct.coerceIn(DOCK_OPACITY),
            dockWidgetDp = dockWidgetDp.coerceIn(DOCK_WIDGET_DP),
            mainPage = mainPage.coerceIn(0, PageOverview.MAX_PAGES - 1),
            extraPages = extraPages.coerceIn(0, PageOverview.MAX_PAGES - 1),
        )

    /** Scaled icon size in dp, rounded, from a base (e.g. 52 home, 44 dock). */
    fun iconDp(base: Int): Int = (base * clamped().iconScalePct + 50) / 100

    /** Split the dock package list into rows of [dockIcons], dropping overflow past capacity. */
    fun dockRowsOf(packages: List<String>): List<List<String>> {
        val c = clamped()
        return packages.take(c.dockCapacity).chunked(c.dockIcons)
    }

    /**
     * Split the dock package list into swipeable pages, each holding up to [dockRows] rows of
     * [dockIcons] packages. When [includeEmptyPages] is true, trailing empty pages are included
     * up to [dockPages] so the dock pager always exposes all configured pages.
     */
    fun dockPagesOf(packages: List<String>, includeEmptyPages: Boolean = true): List<List<List<String>>> {
        val c = clamped()
        val perPage = c.dockPageCapacity
        val populated = packages.take(c.dockCapacity).chunked(perPage).map { it.chunked(c.dockIcons) }
        if (!includeEmptyPages) return populated
        return List(c.dockPages) { idx -> populated.getOrElse(idx) { emptyList() } }
    }

    /** Zero-based dock page index that holds [pkg], or null if not within [dockCapacity]. */
    fun dockPageIndexOf(packages: List<String>, pkg: String): Int? {
        val c = clamped()
        val idx = packages.take(c.dockCapacity).indexOf(pkg)
        if (idx < 0) return null
        return idx / c.dockPageCapacity
    }

    /**
     * Maximum icon outer diameter (in dp) that fits [slotCount] equal-weight cells inside
     * [availableWidthDp] without clipping, leaving [cellHorizontalPaddingDp] on each side of
     * every cell.
     */
    fun dockIconMaxDp(availableWidthDp: Int, slotCount: Int, cellHorizontalPaddingDp: Int = 4): Int {
        val slots = slotCount.coerceAtLeast(1)
        val perSlot = availableWidthDp / slots
        return (perSlot - cellHorizontalPaddingDp * 2).coerceAtLeast(24)
    }

    /** Pin to dock: no-op if present; when full, the oldest entry falls off. */
    fun pinToDock(dock: List<String>, pkg: String): List<String> {
        if (pkg in dock) return dock
        val cap = clamped().dockCapacity
        return (dock + pkg).takeLast(cap)
    }

    fun encode(): String =
        listOf(
            "dockIcons=$dockIcons", "dockRows=$dockRows", "dockPages=$dockPages", "dockSwipeUp=$dockSwipeUp",
            "iconScalePct=$iconScalePct", "showLabels=$showLabels", "labelSizeSp=$labelSizeSp",
            "homeRows=$homeRows", "drawerColumns=$drawerColumns", "drawerRows=$drawerRows",
            "dockBackground=$dockBackground", "dockRadiusDp=$dockRadiusDp", "dockOpacityPct=$dockOpacityPct",
            "dockLabels=$dockLabels", "dockWidgetDp=$dockWidgetDp", "iconShape=${iconShape.name}",
            "scrollEffect=${scrollEffect.name}", "infiniteScroll=$infiniteScroll", "layoutLocked=$layoutLocked", "drawerMostUsed=$drawerMostUsed",
            "drawerFastScroll=$drawerFastScroll", "drawerRememberPosition=$drawerRememberPosition",
            "drawerCloseAfterLaunch=$drawerCloseAfterLaunch", "homeSearchBar=$homeSearchBar", "hideStatusBar=$hideStatusBar",
            "darkStatusIcons=$darkStatusIcons", "openAnimation=${openAnimation.name}", "wallpaperScroll=$wallpaperScroll",
            "folderStyle=${folderStyle.name}", "folderShape=${folderShape.name}",
            "mainPage=$mainPage", "extraPages=$extraPages",
        ).joinToString(";")

    companion object {
        val DOCK_ICONS = 3..7
        val DOCK_ROWS = 1..2
        val DOCK_PAGES = 1..5
        val ICON_SCALE = 70..140
        val LABEL_SP = 8..16
        val HOME_ROWS = 3..8
        val DRAWER_COLUMNS = 3..7
        val DRAWER_ROWS = 4..9
        val DOCK_RADIUS = 0..40
        val DOCK_OPACITY = 0..100
        val DOCK_WIDGET_DP = 56..240

        /** Tolerant: unknown keys and bad values fall back to defaults, then everything is clamped. */
        fun decode(text: String?): HomeLayoutConfig {
            val d = HomeLayoutConfig()
            if (text.isNullOrBlank()) return d
            val m = text.split(';').mapNotNull { kv ->
                val i = kv.indexOf('=')
                if (i <= 0) null else kv.substring(0, i).trim() to kv.substring(i + 1).trim()
            }.toMap()
            fun i(k: String, def: Int) = m[k]?.toIntOrNull() ?: def
            fun b(k: String, def: Boolean) = m[k]?.toBooleanStrictOrNull() ?: def
            return HomeLayoutConfig(
                dockIcons = i("dockIcons", d.dockIcons),
                dockRows = i("dockRows", d.dockRows),
                dockPages = i("dockPages", d.dockPages),
                dockSwipeUp = b("dockSwipeUp", d.dockSwipeUp),
                iconScalePct = i("iconScalePct", d.iconScalePct),
                showLabels = b("showLabels", d.showLabels),
                labelSizeSp = i("labelSizeSp", d.labelSizeSp),
                homeRows = i("homeRows", d.homeRows),
                drawerColumns = i("drawerColumns", d.drawerColumns),
                drawerRows = i("drawerRows", d.drawerRows),
                dockBackground = b("dockBackground", d.dockBackground),
                dockRadiusDp = i("dockRadiusDp", d.dockRadiusDp),
                dockOpacityPct = i("dockOpacityPct", d.dockOpacityPct),
                dockLabels = b("dockLabels", d.dockLabels),
                dockWidgetDp = i("dockWidgetDp", d.dockWidgetDp),
                iconShape = IconShape.fromName(m["iconShape"]),
                scrollEffect = ScrollEffect.fromName(m["scrollEffect"]),
                infiniteScroll = b("infiniteScroll", d.infiniteScroll),
                layoutLocked = b("layoutLocked", d.layoutLocked),
                drawerMostUsed = b("drawerMostUsed", d.drawerMostUsed),
                drawerFastScroll = b("drawerFastScroll", d.drawerFastScroll),
                drawerRememberPosition = b("drawerRememberPosition", d.drawerRememberPosition),
                drawerCloseAfterLaunch = b("drawerCloseAfterLaunch", d.drawerCloseAfterLaunch),
                homeSearchBar = b("homeSearchBar", d.homeSearchBar),
                hideStatusBar = b("hideStatusBar", d.hideStatusBar),
                darkStatusIcons = b("darkStatusIcons", d.darkStatusIcons),
                wallpaperScroll = b("wallpaperScroll", d.wallpaperScroll),
                openAnimation = OpenAnimation.fromName(m["openAnimation"]),
                folderStyle = FolderStyle.fromName(m["folderStyle"]),
                folderShape = FolderShape.fromName(m["folderShape"]),
                mainPage = i("mainPage", d.mainPage),
                extraPages = i("extraPages", d.extraPages),
            ).clamped()
        }
    }
}
