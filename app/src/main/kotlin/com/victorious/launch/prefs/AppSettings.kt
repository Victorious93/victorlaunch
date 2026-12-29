package com.victorious.launch.prefs

import com.victorious.launch.core.launcher.SpacePanel
import com.victorious.launch.core.launcher.VictorSpaces
import android.content.Context
import android.content.SharedPreferences
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.DrawerModel
import com.victorious.launch.core.launcher.DrawerTab
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HomeGesture
import com.victorious.launch.core.protocol.Protocol
import com.victorious.launch.core.protocol.TrustedPeers
import com.victorious.launch.core.theme.FleetIconStyle
import com.victorious.launch.core.theme.FleetThemeMode
import com.victorious.launch.mods.ModsTool
import com.victorious.launch.theme.FleetThemePublisher
import java.security.SecureRandom
import org.json.JSONArray
import org.json.JSONObject

class AppSettings private constructor(context: Context, val homeSpace: HomeSpace) {
    constructor(context: Context) : this(context, HomeSpace.PERSONAL)

    // Keep callbacks bound to the Space in which the edit began.
    fun forHome(space: HomeSpace): AppSettings = if (space == homeSpace) this else AppSettings(app, space)

    enum class HomeSpace(val id: String) {
        PERSONAL("personal"),
        DEVELOPER("developer"),
    }

    data class SpaceLayout(val dock: List<String>, val items: List<WorkspaceItem>)

    private fun HomeSpace.key(base: String) = if (this == HomeSpace.PERSONAL) base else "spaces.$id.$base"

    /** A malformed destination must never replace a working Home. */
    fun spaceLayout(space: HomeSpace): SpaceLayout? =
        try {
            SpaceLayout(stringList(space.key(KEY_DOCK)), workspace(space.key(KEY_WORKSPACE)))
        } catch (_: org.json.JSONException) {
            null
        } catch (_: ClassCastException) {
            null
        }

    fun selectedSpace(): HomeSpace {
        val id = prefs.all["spaces.selected"]
        return HomeSpace.entries.firstOrNull { it.id == id && spaceLayout(it) != null }
            ?: HomeSpace.PERSONAL
    }

    fun selectSpace(space: HomeSpace): Boolean {
        if (spaceLayout(space) == null) return false
        prefs.edit().putString("spaces.selected", space.id).apply()
        return true
    }

    /** An explicit destination keeps delayed edits from following a Space switch.
     * Personal still uses the existing edit paths, including widget ID cleanup.
     */
    fun saveDeveloperLayout(layout: SpaceLayout): Boolean {
        if (homeLayout().layoutLocked) return false
        if (layout.items.any { it.kind == WorkspaceItem.KIND_WIDGET || it.widgetId != null }) return false
        if (layout.items.any { it.kind == WorkspaceItem.KIND_APP && it.packageName.isBlank() }) return false
        val space = HomeSpace.DEVELOPER
        prefs.edit()
            .putString(space.key(KEY_DOCK), JSONArray(layout.dock).toString())
            .putString(space.key(KEY_WORKSPACE), encodeWorkspace(layout.items))
            .apply()
        return true
    }

    // ---- VictorSpaces recovery (roadmap item 4) ----

    private fun isWidgetItem(item: WorkspaceItem) =
        item.kind == WorkspaceItem.KIND_WIDGET || item.widgetId != null

    /** Both Spaces as they are now, widgets and dock widget ids included (kept on the phone only). */
    fun storedSpaces(): com.victorious.launch.core.launcher.StoredSpaces {
        val spaces = LinkedHashMap<String, com.victorious.launch.core.launcher.StoredSpaceLayout>()
        for (space in HomeSpace.entries) {
            val layout = spaceLayout(space) ?: SpaceLayout(emptyList(), emptyList())
            val scoped = forHome(space)
            val look = scoped.homeLayout()
            spaces[space.id] =
                com.victorious.launch.core.launcher.StoredSpaceLayout(
                    com.victorious.launch.core.launcher.SpaceLayoutData(layout.dock, layout.items, look.mainPage, look.extraPages),
                    scoped.dockWidgetId(),
                )
        }
        val selected = (prefs.all["spaces.selected"] as? String) ?: HomeSpace.PERSONAL.id
        return com.victorious.launch.core.launcher.StoredSpaces(selected, spaces)
    }

    /** Versioned layout export of both Spaces: no widgets, secrets, grants, privacy or pairing state. */
    fun exportSpaceLayouts(): String =
        com.victorious.launch.core.launcher.SpaceLayoutExport.exportJson(
            storedSpaces().spaces.mapValues { it.value.layout },
        )

    /** Keeps the current Space layouts as the last working layout. */
    fun saveLastWorkingLayout() {
        prefs.edit()
            .putString(KEY_LAST_WORKING, com.victorious.launch.core.launcher.SpaceLayoutExport.encodeStored(storedSpaces()))
            .apply()
    }

    fun lastWorkingLayout(): com.victorious.launch.core.launcher.StoredSpaces? =
        com.victorious.launch.core.launcher.SpaceLayoutExport.decodeStored(prefs.getString(KEY_LAST_WORKING, null))

    fun hasLastWorkingLayout(): Boolean = lastWorkingLayout() != null

    /**
     * After an import or a roll back, clean Home draws don't replace the kept layout until you keep
     * the current one, so the layout from before the import stays available.
     */
    fun isLastWorkingHeld(): Boolean = prefs.getBoolean(KEY_LAST_WORKING_HELD, false)

    fun keepCurrentAsLastWorking() {
        saveLastWorkingLayout()
        prefs.edit().putBoolean(KEY_LAST_WORKING_HELD, false).apply()
    }

    /** A clean Home draw commits the current layouts as known-good, unless an import holds the kept one. */
    fun commitKnownGoodLayout() {
        if (!isLastWorkingHeld()) saveLastWorkingLayout()
    }

    /**
     * Applies a previewed import to the Spaces in the file. The layouts from before are kept as the
     * last working layout first. Widgets already on a Space stay; dock widget ids, privacy settings,
     * locks and pairing are not touched. Returns false (and changes nothing) if the kept copy can't be saved.
     */
    fun applySpaceImport(spaces: Map<String, com.victorious.launch.core.launcher.SpaceLayoutData>): Boolean {
        val before = com.victorious.launch.core.launcher.SpaceLayoutExport.encodeStored(storedSpaces())
        if (!prefs.edit().putString(KEY_LAST_WORKING, before).putBoolean(KEY_LAST_WORKING_HELD, true).commit()) return false
        val edit = prefs.edit()
        for (space in HomeSpace.entries) {
            val incoming = spaces[space.id] ?: continue
            val widgets = spaceLayout(space)?.items.orEmpty().filter { isWidgetItem(it) }
            val scoped = forHome(space)
            edit.putString(space.key(KEY_DOCK), JSONArray(incoming.dock).toString())
            edit.putString(space.key(KEY_WORKSPACE), encodeWorkspace(incoming.workspace.filterNot { isWidgetItem(it) } + widgets))
            val look = scoped.homeLayout().copy(mainPage = incoming.mainPage, extraPages = incoming.extraPages).clamped()
            edit.putString(space.key(KEY_HOME_LAYOUT), look.encode())
        }
        return edit.commit()
    }

    /**
     * Puts back the last working layout in one step. The layouts showing now become the kept one,
     * so a roll back can itself be undone. Returns false if there is no readable kept layout.
     */
    fun restoreLastWorkingLayout(): Boolean {
        val kept = lastWorkingLayout() ?: return false
        val now = com.victorious.launch.core.launcher.SpaceLayoutExport.encodeStored(storedSpaces())
        val edit = prefs.edit()
        for (space in HomeSpace.entries) {
            val s = kept.spaces[space.id] ?: continue
            val scoped = forHome(space)
            edit.putString(space.key(KEY_DOCK), JSONArray(s.layout.dock).toString())
            edit.putString(space.key(KEY_WORKSPACE), encodeWorkspace(s.layout.workspace))
            edit.putInt(space.key(KEY_DOCK_WIDGET), s.dockWidgetId ?: -1)
            val look = scoped.homeLayout().copy(mainPage = s.layout.mainPage, extraPages = s.layout.extraPages).clamped()
            edit.putString(space.key(KEY_HOME_LAYOUT), look.encode())
        }
        val selected = HomeSpace.entries.firstOrNull { it.id == kept.selected && it.id in kept.spaces } ?: HomeSpace.PERSONAL
        edit.putString("spaces.selected", selected.id)
        edit.putString(KEY_LAST_WORKING, now)
        edit.putBoolean(KEY_LAST_WORKING_HELD, true)
        return edit.commit()
    }

    // ---- Safe startup ----

    fun safeStartupState(): com.victorious.launch.core.launcher.SafeStartup.State =
        com.victorious.launch.core.launcher.SafeStartup.State(
            pending = prefs.getBoolean(KEY_STARTUP_PENDING, false),
            failures = prefs.getInt(KEY_STARTUP_FAILURES, 0),
            lastFailureAtMs = prefs.getLong(KEY_STARTUP_LAST_FAILURE, 0L),
            safeMode = prefs.getBoolean(KEY_SAFE_STARTUP, false),
        )

    /** Written to disk before returning, so a crash right after is still counted. */
    fun setSafeStartupState(state: com.victorious.launch.core.launcher.SafeStartup.State) {
        prefs.edit()
            .putBoolean(KEY_STARTUP_PENDING, state.pending)
            .putInt(KEY_STARTUP_FAILURES, state.failures)
            .putLong(KEY_STARTUP_LAST_FAILURE, state.lastFailureAtMs)
            .putBoolean(KEY_SAFE_STARTUP, state.safeMode)
            .commit()
    }

    fun visiblePanels(): Set<SpacePanel> {
        val names = prefs.getStringSet(homeSpace.key("space_panels"), emptySet()).orEmpty()
        val choices = localPanels.filterTo(mutableSetOf()) { it.name in names }
        return VictorSpaces.resolve(
            homeSpace.id, mapOf(homeSpace.id to choices), localPanels, safeMode = isSafeStartup(),
        ).panels
    }

    fun setPanels(panels: Set<SpacePanel>): Boolean {
        if (isSafeStartup() || homeLayout().layoutLocked || !localPanels.containsAll(panels)) return false
        prefs.edit().putStringSet(homeSpace.key("space_panels"), panels.map { it.name }.toSet()).apply()
        return true
    }

    fun shelfNote(): String =
        if (SpacePanel.SHELF in visiblePanels()) prefs.getString(homeSpace.key("shelf_note"), "").orEmpty() else ""

    fun saveShelfNote(text: String): Boolean {
        if (text.length > SHELF_LIMIT || SpacePanel.SHELF !in visiblePanels()) return false
        val key = homeSpace.key("shelf_note")
        val edit = prefs.edit()
        if (text.isBlank()) edit.remove(key) else edit.putString(key, text)
        edit.apply()
        return true
    }

    fun isSafeStartup(): Boolean = prefs.getBoolean(KEY_SAFE_STARTUP, false)


    data class RestorePoint(
        val layout: SpaceLayout,
        val mainPage: Int,
        val extraPages: Int,
        val savedAt: Long,
    )

    private fun restoreKey(name: String) = "spaces.${homeSpace.id}.restore.v1.$name"

    private fun currentPoint(): RestorePoint? {
        val layout = spaceLayout(homeSpace) ?: return null
        val look = homeLayout()
        return RestorePoint(layout, look.mainPage, look.extraPages, System.currentTimeMillis())
    }

    private fun SharedPreferences.Editor.keep(point: RestorePoint): SharedPreferences.Editor =
        putString(restoreKey(KEY_DOCK), JSONArray(point.layout.dock).toString())
            .putString(restoreKey(KEY_WORKSPACE), encodeWorkspace(point.layout.items))
            .putInt(restoreKey("main"), point.mainPage)
            .putInt(restoreKey("extra"), point.extraPages)
            .putLong(restoreKey("time"), point.savedAt)

    fun saveRestorePoint(): Boolean {
        val point = currentPoint() ?: return false
        prefs.edit().keep(point).apply()
        return true
    }

    fun restorePoint(): RestorePoint? = runCatching {
        val saved = prefs.getLong(restoreKey("time"), 0L)
        require(saved > 0)
        val dock = stringList(restoreKey(KEY_DOCK))
        val items = workspace(restoreKey(KEY_WORKSPACE))
        // Reject missing, truncated or partially decoded records.
        require(JSONArray(dock).toString() == prefs.getString(restoreKey(KEY_DOCK), null))
        require(encodeWorkspace(items) == prefs.getString(restoreKey(KEY_WORKSPACE), null))
        val main = prefs.getInt(restoreKey("main"), -1)
        val extra = prefs.getInt(restoreKey("extra"), -1)
        val limit = com.victorious.launch.core.launcher.PageOverview.MAX_PAGES
        require(main in 0 until limit && extra in 0 until limit)
        RestorePoint(SpaceLayout(dock, items), main, extra, saved)
    }.getOrNull()

    /** Compare with the preview again. Never revive a released widget or drop a live binding. */
    fun restoreProblem(point: RestorePoint): String? {
        if (homeLayout().layoutLocked) return "Unlock the layout first."
        if (restorePoint() != point) return "The saved layout changed. Open the preview again."
        val live = spaceLayout(homeSpace) ?: return "Cannot read the current layout."
        fun widgets(layout: SpaceLayout) = layout.items
            .flatMap { com.victorious.launch.core.launcher.WidgetStacks.ids(it) }.sorted()
        if (widgets(live) != widgets(point.layout)) return "Home widgets changed. Save a new restore point."
        return null
    }

    fun restoreLayout(point: RestorePoint): Boolean {
        if (restoreProblem(point) != null) return false
        val current = currentPoint() ?: return false
        val look = homeLayout().copy(mainPage = point.mainPage, extraPages = point.extraPages)
        // One preference transaction swaps the layouts. Locks, grants and dock widgets stay live.
        prefs.edit().keep(current)
            .putString(homeSpace.key(KEY_DOCK), JSONArray(point.layout.dock).toString())
            .putString(homeSpace.key(KEY_WORKSPACE), encodeWorkspace(point.layout.items))
            .putString(homeSpace.key(KEY_HOME_LAYOUT), look.clamped().encode())
            .apply()
        return true
    }

    private val app = context.applicationContext
    private val prefs: SharedPreferences =
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val pairing: SharedPreferences =
        context.applicationContext.getSharedPreferences(PAIRING, Context.MODE_PRIVATE)

    @Synchronized
    fun nodeId(): String {
        prefs.getString(KEY_NODE_ID, null)?.let { if (Protocol.isValidNodeId(it)) return it }
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val id = Protocol.NODE_ID_PREFIX + bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY_NODE_ID, id).commit()
        return id
    }

    fun isExternalControlEnabled(): Boolean = prefs.getBoolean(KEY_EXTERNAL, false)

    fun setExternalControlEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EXTERNAL, enabled).apply()
    }

    /**
     * "Always allow" for the pinned controller's app.launch / layout.set / panel.open.
     * Default OFF: DroidCommand AI asks on the phone first. Stored under a new key, so an
     * install that had the old ON-by-default switch also starts at ask first (2026-12-24).
     */
    fun isControllerFullControlEnabled(): Boolean = prefs.getBoolean(KEY_CONTROLLER_FULL, false)

    fun setControllerFullControlEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CONTROLLER_FULL, enabled).apply()
    }

    fun isShizukuEnabled(): Boolean = prefs.getBoolean(KEY_SHIZUKU, false)

    fun setShizukuEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHIZUKU, enabled).apply()
    }

    /** The app store the search bar's store button opens without asking; null means ask. */
    fun defaultAppStore(): String? = prefs.getString("default_app_store", null)

    fun setDefaultAppStore(packageName: String?) {
        prefs.edit().apply { if (packageName == null) remove("default_app_store") else putString("default_app_store", packageName) }.apply()
    }

    /** Opt-in: allow VictorLaunch to run `su` for dev tools. Off by default; su is never run otherwise. */
    fun isRootShellAllowed(): Boolean = prefs.getBoolean("root_shell_allowed", false)

    fun setRootShellAllowed(allowed: Boolean) {
        prefs.edit().putBoolean("root_shell_allowed", allowed).apply()
    }

    fun isModsMasterEnabled(): Boolean = prefs.getBoolean(KEY_MODS_MASTER, false)

    fun setModsMasterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MODS_MASTER, enabled).apply()
    }

    fun isModEnabled(tool: ModsTool): Boolean = prefs.getBoolean(modKey(tool), false)

    fun setModEnabled(tool: ModsTool, enabled: Boolean) {
        prefs.edit().putBoolean(modKey(tool), enabled).apply()
    }

    /** Add-ons switched on or off on the Add-ons page; one that isn't saved uses its default. */
    fun addOnChoices(): Map<com.victorious.launch.core.addons.AddOnId, Boolean> =
        com.victorious.launch.core.addons.AddOnCatalog.decode(prefs.getString(KEY_ADD_ONS, null))

    fun setAddOn(id: com.victorious.launch.core.addons.AddOnId, on: Boolean) {
        val next = addOnChoices() + (id to on)
        prefs.edit().putString(KEY_ADD_ONS, com.victorious.launch.core.addons.AddOnCatalog.encode(next)).apply()
    }

    /** Trackpad page on Home (after the last home page). On by default. */
    fun isTrackpadPageEnabled(): Boolean = prefs.getBoolean(KEY_TRACKPAD_PAGE, true)

    fun setTrackpadPageEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TRACKPAD_PAGE, enabled).apply()
    }

    /** Trackpad pointer speed, percent of finger movement (25 to 300). */
    fun trackpadSensitivityPct(): Int =
        prefs.getInt(KEY_TRACKPAD_SENSITIVITY, 100)
            .coerceIn(com.victorious.launch.core.trackpad.MoveBatcher.SENSITIVITY)

    fun setTrackpadSensitivityPct(pct: Int) {
        prefs.edit()
            .putInt(KEY_TRACKPAD_SENSITIVITY, pct.coerceIn(com.victorious.launch.core.trackpad.MoveBatcher.SENSITIVITY))
            .apply()
    }

    /** Trackpad acceleration, 0 (off) to 100. */
    fun trackpadAccelerationPct(): Int =
        prefs.getInt(KEY_TRACKPAD_ACCEL, 0)
            .coerceIn(com.victorious.launch.core.trackpad.MoveBatcher.ACCELERATION)

    fun setTrackpadAccelerationPct(pct: Int) {
        prefs.edit()
            .putInt(KEY_TRACKPAD_ACCEL, pct.coerceIn(com.victorious.launch.core.trackpad.MoveBatcher.ACCELERATION))
            .apply()
    }

    fun isNetworkMonitorEnabled(): Boolean = prefs.getBoolean(KEY_NET_MONITOR, false)

    fun setNetworkMonitorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NET_MONITOR, enabled).apply()
    }

    /** Low battery alert. Off by default; on Android 13+ it also needs the notification permission. */
    fun isBatteryAlertEnabled(): Boolean = prefs.getBoolean(KEY_BATTERY_ALERT, false)

    fun setBatteryAlertEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BATTERY_ALERT, enabled).putBoolean(KEY_BATTERY_ALERT_ARMED, true).commit()
    }

    /** The level the alert fires at, 2 to 14 percent. */
    fun batteryAlertPct(): Int =
        com.victorious.launch.core.battery.BatteryAlert.clamp(
            prefs.getInt(KEY_BATTERY_ALERT_PCT, com.victorious.launch.core.battery.BatteryAlert.DEFAULT_PCT),
        )

    /** A new level arms the alert again, so the next drop to it is announced. */
    fun setBatteryAlertPct(pct: Int) {
        prefs.edit()
            .putInt(KEY_BATTERY_ALERT_PCT, com.victorious.launch.core.battery.BatteryAlert.clamp(pct))
            .putBoolean(KEY_BATTERY_ALERT_ARMED, true)
            .commit()
    }

    /** False after the alert fired, until the phone charges. Written with commit so two readers can't both fire. */
    fun isBatteryAlertArmed(): Boolean = prefs.getBoolean(KEY_BATTERY_ALERT_ARMED, true)

    fun setBatteryAlertArmed(armed: Boolean) {
        prefs.edit().putBoolean(KEY_BATTERY_ALERT_ARMED, armed).commit()
    }

    fun isNetworkBlock2g(): Boolean = prefs.getBoolean(KEY_NET_BLOCK_2G, false)

    fun setNetworkBlock2g(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NET_BLOCK_2G, enabled).apply()
    }

    fun isNetworkLockLteNr(): Boolean = prefs.getBoolean(KEY_NET_LOCK_LTE_NR, false)

    fun setNetworkLockLteNr(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NET_LOCK_LTE_NR, enabled).apply()
    }

    fun isNetworkAutoRecover(): Boolean = prefs.getBoolean(KEY_NET_AUTO_RECOVER, false)

    fun setNetworkAutoRecover(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NET_AUTO_RECOVER, enabled).apply()
    }

    fun launcherPreferences(): LauncherPreferences =
        LauncherPreferences(
            dock = stringList(homeSpace.key(KEY_DOCK)),
            workspace = workspace(homeSpace.key(KEY_WORKSPACE)),
            hiddenPackages = stringList(KEY_HIDDEN),
            lockedPackages = stringList(KEY_LOCKED),
            lockedFolders = stringList(KEY_LOCKED_FOLDERS),
            islandTabLocked = prefs.getBoolean(KEY_ISLAND_LOCKED, false),
            gridColumns = prefs.getInt(KEY_GRID, 4),
            externalControlEnabled = false,
            pairedControllerPackage = pairing.getString(KEY_PAIRED_PKG, null),
        )

    /** Launcher prefs plus the parts only a backup needs (drawer tabs), for export and import. */
    fun backupPreferences(): LauncherPreferences =
        launcherPreferences().copy(
            drawerTabs = drawerTabs(),
            iconOverrides = iconOverrides(),
            iconSwipes = iconSwipes(),
            gestures = gestureBindings(),
            customShortcuts = customShortcuts(),
            homeLook = homeLayout(),
            categoryOverrides = categoryOverrides(),
        )

    /** The launcher settings a zip backup carries ([FullBackup.SETTINGS]), as stored now. */
    fun backupSettings(): Map<String, kotlinx.serialization.json.JsonPrimitive> =
        com.victorious.launch.core.backup.FullBackup.settingsFrom(prefs.all)

    /**
     * Writes settings from a zip backup. Only [FullBackup.SETTINGS] keys of the right type and
     * range are taken, so a file can't turn on a switch that needs its own confirm.
     */
    fun applyBackupSettings(values: Map<String, kotlinx.serialization.json.JsonPrimitive>) {
        val full = com.victorious.launch.core.backup.FullBackup
        val clean = full.settingsFrom(full.rawValues(values))
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val wasAutoAdd = isAutoAddNewApps()
        val edit = prefs.edit()
        val raw = full.rawValues(clean)
        full.SETTINGS.forEach { s ->
            when (val v = raw[s.key]) {
                is Boolean -> edit.putBoolean(s.key, v)
                is Int -> edit.putInt(s.key, v)
                is String -> edit.putString(s.key, v)
                else -> Unit
            }
        }
        // Turning on "add new apps" starts from now, so apps already installed aren't added.
        if (raw[KEY_AUTO_ADD_NEW_APPS] == true && !wasAutoAdd) edit.putLong(KEY_AUTO_ADD_WATERMARK, now)
        val themeChanged = clean.keys.any { it in THEME_KEYS }
        if (themeChanged) edit.putLong(KEY_THEME_UPDATED, now)
        edit.commit()
        if (themeChanged) FleetThemePublisher.publish(app, this)
    }

    fun applyPreferences(incoming: LauncherPreferences) {
        val forced = incoming.copy(externalControlEnabled = false)
        // Null tabs mean the caller didn't load them; leave the phone's tabs as they are.
        forced.drawerTabs?.let { setDrawerTabs(it) }
        forced.iconOverrides?.let {
            prefs.edit().putString(KEY_ICON_OVERRIDES, com.victorious.launch.core.launcher.IconOverrides.encode(it)).apply()
        }
        forced.gestures?.let { prefs.edit().putString(KEY_GESTURES, GestureMap.encode(it)).apply() }
        forced.customShortcuts?.let { setCustomShortcuts(it) }
        forced.homeLook?.let { setHomeLayout(it) }
        forced.categoryOverrides?.let {
            prefs.edit().putString(KEY_CATEGORY_OVERRIDES, DrawerModel.encodeOverrides(it)).apply()
        }
        forced.iconSwipes?.let {
            prefs.edit().putString(KEY_ICON_SWIPES, com.victorious.launch.core.launcher.IconSwipes.encode(it)).apply()
        }
        prefs.edit()
            .putString(KEY_DOCK, JSONArray(forced.dock).toString())
            .putString(KEY_WORKSPACE, encodeWorkspace(forced.workspace))
            .putString(KEY_HIDDEN, JSONArray(forced.hiddenPackages).toString())
            .putString(KEY_LOCKED, JSONArray(forced.lockedPackages).toString())
            .putString(KEY_LOCKED_FOLDERS, JSONArray(forced.lockedFolders).toString())
            .putBoolean(KEY_ISLAND_LOCKED, forced.islandTabLocked)
            .putInt(KEY_GRID, forced.gridColumns.coerceIn(3, 6))
            .putBoolean(KEY_EXTERNAL, false)
            .apply()
    }

    fun gestureBindings(): Map<HomeGesture, GestureBinding> = GestureMap.decode(prefs.getString(KEY_GESTURES, null))

    fun setGestureBinding(gesture: HomeGesture, binding: GestureBinding) {
        val next = gestureBindings().toMutableMap().apply { put(gesture, binding) }
        prefs.edit().putString(KEY_GESTURES, GestureMap.encode(next)).apply()
    }

    fun drawerTabs(): List<DrawerTab> = DrawerModel.decodeTabs(prefs.getString(KEY_DRAWER_TABS, null))

    /** Categories the user picked for apps (app menu, Move to category), keyed by package. */
    fun categoryOverrides(): Map<String, com.victorious.launch.core.launcher.AppCategory> =
        DrawerModel.decodeOverrides(prefs.getString(KEY_CATEGORY_OVERRIDES, null))

    /** Sets [pkg]'s drawer category; null goes back to the automatic one. */
    fun setCategoryOverride(pkg: String, category: com.victorious.launch.core.launcher.AppCategory?) {
        val next = DrawerModel.withOverride(categoryOverrides(), pkg, category)
        prefs.edit().putString(KEY_CATEGORY_OVERRIDES, DrawerModel.encodeOverrides(next)).apply()
    }

    /** Settings per app: package -> (setting id -> value). Kept out of backups on purpose. */
    fun perAppProfiles(): Map<String, Map<String, String>> =
        com.victorious.launch.core.perapp.PerAppSettings.decodeProfiles(prefs.getString(KEY_PER_APP_PROFILES, null))

    fun setPerAppChoice(pkg: String, settingId: String, value: String?) {
        val next = com.victorious.launch.core.perapp.PerAppSettings.withChoice(perAppProfiles(), pkg, settingId, value)
        prefs.edit().putString(KEY_PER_APP_PROFILES, com.victorious.launch.core.perapp.PerAppSettings.encodeProfiles(next)).apply()
    }

    fun clearPerApp(pkg: String) {
        val next = perAppProfiles().filterKeys { it != pkg }
        prefs.edit().putString(KEY_PER_APP_PROFILES, com.victorious.launch.core.perapp.PerAppSettings.encodeProfiles(next)).apply()
    }

    /** What VictorLaunch changed for the app now open, so coming home (or a restart) can put it back. */
    fun perAppPending(): String? = prefs.getString(KEY_PER_APP_PENDING, null)

    /** Written with commit(): it has to survive VictorLaunch being killed right after the app opens. */
    fun setPerAppPending(raw: String?) {
        prefs.edit().apply { if (raw == null) remove(KEY_PER_APP_PENDING) else putString(KEY_PER_APP_PENDING, raw) }.commit()
    }

    fun setDrawerTabs(tabs: List<DrawerTab>) {
        prefs.edit().putString(KEY_DRAWER_TABS, DrawerModel.encodeTabs(tabs)).apply()
    }

    /** Add newly installed apps to home (off by default). */
    fun isAutoAddNewApps(): Boolean = prefs.getBoolean(KEY_AUTO_ADD_NEW_APPS, false)

    /** Turning it on starts the watermark at [nowMs], so apps already installed are left alone. */
    fun setAutoAddNewApps(enabled: Boolean, nowMs: Long) {
        prefs.edit()
            .putBoolean(KEY_AUTO_ADD_NEW_APPS, enabled)
            .putLong(KEY_AUTO_ADD_WATERMARK, if (enabled) nowMs else 0L)
            .apply()
    }

    fun autoAddWatermarkMs(): Long = prefs.getLong(KEY_AUTO_ADD_WATERMARK, 0L)

    fun setAutoAddWatermarkMs(ms: Long) {
        prefs.edit().putLong(KEY_AUTO_ADD_WATERMARK, ms).apply()
    }

    fun isShowHiddenInDrawer(): Boolean = prefs.getBoolean(KEY_SHOW_HIDDEN, false)

    fun setShowHiddenInDrawer(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_HIDDEN, show).apply()
    }

    fun homeLayout(): com.victorious.launch.core.launcher.HomeLayoutConfig {
        val shared = com.victorious.launch.core.launcher.HomeLayoutConfig.decode(prefs.getString(KEY_HOME_LAYOUT, null))
        if (homeSpace == HomeSpace.PERSONAL) return shared
        val pages = com.victorious.launch.core.launcher.HomeLayoutConfig.decode(prefs.getString(homeSpace.key(KEY_HOME_LAYOUT), null))
        return shared.copy(mainPage = pages.mainPage, extraPages = pages.extraPages)
    }

    fun setHomeLayout(config: com.victorious.launch.core.launcher.HomeLayoutConfig) {
        prefs.edit().putString(homeSpace.key(KEY_HOME_LAYOUT), config.clamped().encode()).apply()
    }

    fun setGridColumns(columns: Int) {
        prefs.edit().putInt(KEY_GRID, columns.coerceIn(3, 6)).apply()
    }

    fun setDock(packages: List<String>) {
        prefs.edit().putString(homeSpace.key(KEY_DOCK), JSONArray(packages).toString()).apply()
    }

    fun setWorkspace(items: List<WorkspaceItem>) {
        // A newly pinned or restored item on a page whose widgets were placed by cells gets a free cell.
        val settled =
            com.victorious.launch.core.launcher.WidgetGrid.settle(
                items,
                launcherPreferences().gridColumns,
                homeLayout().homeRows,
            )
        prefs.edit().putString(homeSpace.key(KEY_WORKSPACE), encodeWorkspace(settled)).apply()
    }

    fun setHidden(packages: Set<String>) {
        prefs.edit().putString(KEY_HIDDEN, JSONArray(packages.toList()).toString()).apply()
    }

    fun setLockedFolders(keys: List<String>) {
        prefs.edit().putString(KEY_LOCKED_FOLDERS, JSONArray(keys.distinct()).toString()).apply()
    }

    fun guestMode(): com.victorious.launch.core.guest.GuestMode =
        com.victorious.launch.core.guest.GuestMode.decode(prefs.getString(KEY_GUEST_MODE, null))

    fun setGuestMode(mode: com.victorious.launch.core.guest.GuestMode) {
        prefs.edit().putString(KEY_GUEST_MODE, mode.encode()).apply()
    }

    fun setLocked(packages: Set<String>) {
        prefs.edit().putString(KEY_LOCKED, JSONArray(packages.toList()).toString()).apply()
    }

    /**
     * Hide Island (Victorious, 24 Dec 2026): no Island tab, Island button or Island apps on the home screen, dock, drawer
     * or search. Settings still shows Island. Off by default; kept out of backups because it describes this phone's state.
     */
    fun isIslandHidden(): Boolean = prefs.getBoolean(KEY_ISLAND_HIDDEN, false)

    fun setIslandHidden(hidden: Boolean) {
        prefs.edit().putBoolean(KEY_ISLAND_HIDDEN, hidden).apply()
    }

    fun setIslandTabLocked(locked: Boolean) {
        prefs.edit().putBoolean(KEY_ISLAND_LOCKED, locked).apply()
    }

    fun pairedController(): Pairing? {
        val pkg = pairing.getString(KEY_PAIRED_PKG, null) ?: return null
        val cert = pairing.getString(KEY_PAIRED_CERT, null) ?: return null
        return Pairing(pkg, cert)
    }

    fun pairController(pkg: String, certSha256: String) {
        pairing.edit().putString(KEY_PAIRED_PKG, pkg).putString(KEY_PAIRED_CERT, certSha256).apply()
    }

    fun unpairController() {
        pairing.edit().clear().apply()
    }

    fun extraPairings(): List<Pair<String, String>> {
        val row = pairedController() ?: return emptyList()
        return listOf(row.packageName to row.certSha256)
    }

    fun sharePins(): Map<String, List<String>> {
        val raw = prefs.getString(KEY_SHARE_PINS, null) ?: return emptyMap()
        val obj = JSONObject(raw)
        val out = LinkedHashMap<String, List<String>>()
        obj.keys().forEach { pkg ->
            val arr = obj.optJSONArray(pkg) ?: return@forEach
            out[pkg] =
                buildList {
                    for (i in 0 until arr.length()) add(arr.getString(i))
                }
        }
        return out
    }

    fun putSharePin(packageName: String, certSha256: String) {
        val obj = JSONObject(prefs.getString(KEY_SHARE_PINS, "{}") ?: "{}")
        val arr = obj.optJSONArray(packageName) ?: JSONArray()
        val existing = buildList {
            for (i in 0 until arr.length()) add(arr.getString(i))
        }
        if (certSha256 !in existing) arr.put(certSha256)
        obj.put(packageName, arr)
        prefs.edit().putString(KEY_SHARE_PINS, obj.toString()).apply()
    }

    fun isCallerPaired(packageName: String, certs: List<String>): Boolean =
        TrustedPeers.authorize(packageName, certs, extraPairings())

    private fun stringList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) add(arr.getString(i))
        }
    }

    private fun workspace(key: String = KEY_WORKSPACE): List<WorkspaceItem> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val kind = o.optString("kind", WorkspaceItem.KIND_APP)
                val pkg = o.optString("packageName", "")
                if (kind == WorkspaceItem.KIND_APP && pkg.isBlank()) continue
                val children = o.optJSONArray("children")
                add(
                    WorkspaceItem(
                        packageName = pkg,
                        x = o.optInt("x"),
                        y = o.optInt("y"),
                        kind = kind,
                        page = o.optInt("page"),
                        folderId = o.optString("folderId").ifBlank { null },
                        title = o.optString("title").ifBlank { null },
                        children =
                            if (children == null) {
                                emptyList()
                            } else {
                                buildList {
                                    for (c in 0 until children.length()) add(children.getString(c))
                                }
                            },
                        widgetId = if (o.has("widgetId")) o.optInt("widgetId") else null,
                        spanX = o.optInt("spanX", 1),
                        spanY = o.optInt("spanY", 1),
                        placed = o.optBoolean("placed", false),
                    ),
                )
            }
        }
    }

    private fun encodeWorkspace(items: List<WorkspaceItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            val obj =
                JSONObject()
                    .put("packageName", item.packageName)
                    .put("x", item.x)
                    .put("y", item.y)
                    .put("kind", item.kind)
                    .put("page", item.page)
                    .put("spanX", item.spanX)
                    .put("spanY", item.spanY)
            if (item.folderId != null) obj.put("folderId", item.folderId)
            if (item.title != null) obj.put("title", item.title)
            if (item.children.isNotEmpty()) obj.put("children", JSONArray(item.children))
            if (item.widgetId != null) obj.put("widgetId", item.widgetId)
            if (item.placed) obj.put("placed", true)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun iconPackPackage(): String? = prefs.getString(KEY_ICON_PACK, null)?.ifBlank { null }

    fun setIconPackPackage(packageName: String?) {
        val edit = prefs.edit().putString(KEY_ICON_PACK, packageName.orEmpty()).putLong(KEY_THEME_UPDATED, System.currentTimeMillis())
        if (packageName.isNullOrBlank()) {
            if (iconStyle() == FleetIconStyle.ICON_PACK) {
                edit.putString(KEY_ICON_STYLE, FleetIconStyle.SYSTEM.name)
            }
        } else {
            edit.putString(KEY_ICON_STYLE, FleetIconStyle.ICON_PACK.name)
        }
        edit.apply()
        FleetThemePublisher.publish(app, this)
    }

    fun themeMode(): FleetThemeMode = FleetThemeMode.parse(prefs.getString(KEY_THEME_MODE, null))

    fun themeSchedule(): com.victorious.launch.core.theme.ThemeSchedule =
        com.victorious.launch.core.theme.ThemeSchedule.decode(prefs.getString(KEY_THEME_SCHEDULE, null))

    fun setThemeSchedule(schedule: com.victorious.launch.core.theme.ThemeSchedule) {
        prefs.edit()
            .putString(KEY_THEME_SCHEDULE, schedule.encode())
            .putLong(KEY_THEME_UPDATED, System.currentTimeMillis())
            .apply()
        FleetThemePublisher.publish(app, this)
    }

    fun setThemeMode(mode: FleetThemeMode) {
        prefs.edit()
            .putString(KEY_THEME_MODE, mode.name)
            .putLong(KEY_THEME_UPDATED, System.currentTimeMillis())
            .apply()
        FleetThemePublisher.publish(app, this)
    }

    fun iconStyle(): FleetIconStyle {
        val raw = prefs.getString(KEY_ICON_STYLE, null)
        if (!raw.isNullOrBlank()) return FleetIconStyle.parse(raw)
        return if (iconPackPackage() != null) FleetIconStyle.ICON_PACK else FleetIconStyle.SYSTEM
    }

    fun setIconStyle(style: FleetIconStyle) {
        prefs.edit()
            .putString(KEY_ICON_STYLE, style.name)
            .putLong(KEY_THEME_UPDATED, System.currentTimeMillis())
            .apply()
        FleetThemePublisher.publish(app, this)
    }

    fun themeUpdatedAtMs(): Long = prefs.getLong(KEY_THEME_UPDATED, 0L)

    /** Opt-in only. Even if the OS granted listener access, badges stay off until this is true. */
    fun isNotificationBadgesEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_BADGES, false)

    fun setNotificationBadgesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIF_BADGES, enabled).apply()
    }

    /** First-run setup guide state (see core `SetupGuide`). Null until the guide has been decided once. */
    fun setupStateRaw(): String? = prefs.getString(KEY_SETUP_STATE, null)

    fun setSetupState(state: String) {
        prefs.edit().putString(KEY_SETUP_STATE, state).apply()
    }

    fun setupSkippedRaw(): String? = prefs.getString(KEY_SETUP_SKIPPED, null)

    fun setSetupSkippedRaw(raw: String) {
        prefs.edit().putString(KEY_SETUP_SKIPPED, raw).apply()
    }

    /** Calculator and unit converter rows in drawer search. On by default; fully offline. */
    fun isSearchCalculatorEnabled(): Boolean = prefs.getBoolean(KEY_SEARCH_CALC, true)

    fun setSearchCalculatorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEARCH_CALC, enabled).apply()
    }

    /** "Search the web" row in drawer search. Nothing is sent until the row is tapped. */
    fun isSearchWebFallbackEnabled(): Boolean = prefs.getBoolean(KEY_SEARCH_WEB, true)

    fun setSearchWebFallbackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEARCH_WEB, enabled).apply()
    }

    fun webSearchEngine(): com.victorious.launch.core.search.WebSearchEngine =
        com.victorious.launch.core.search.WebSearchEngine.parse(prefs.getString(KEY_SEARCH_ENGINE, null))

    fun setWebSearchEngine(engine: com.victorious.launch.core.search.WebSearchEngine) {
        prefs.edit().putString(KEY_SEARCH_ENGINE, engine.id).apply()
    }

    fun customSearchTemplate(): String? = prefs.getString(KEY_SEARCH_CUSTOM, null)?.ifBlank { null }

    fun setCustomSearchTemplate(template: String?) {
        prefs.edit().putString(KEY_SEARCH_CUSTOM, template?.trim().orEmpty()).apply()
    }

    /** AppWidget id shown in the dock, or null for none. */
    fun dockWidgetId(): Int? = prefs.getInt(homeSpace.key(KEY_DOCK_WIDGET), -1).takeIf { it >= 0 }

    fun setDockWidgetId(id: Int?) {
        prefs.edit().putInt(homeSpace.key(KEY_DOCK_WIDGET), id ?: -1).apply()
    }

    /** Widgets on the widget page left of home, top to bottom, for this Space. */
    fun widgetPage(): List<com.victorious.launch.core.launcher.WidgetPageEntry> =
        com.victorious.launch.core.launcher.WidgetPageLayout.decode(prefs.getString(homeSpace.key(KEY_WIDGET_PAGE), null))

    fun setWidgetPage(list: List<com.victorious.launch.core.launcher.WidgetPageEntry>) {
        prefs.edit().putString(homeSpace.key(KEY_WIDGET_PAGE), com.victorious.launch.core.launcher.WidgetPageLayout.encode(list)).apply()
    }

    /** Widget ids on the widget page of every Space, so none is freed as unused. */
    fun allWidgetPageIds(): List<Int> =
        HomeSpace.entries.flatMap { space ->
            com.victorious.launch.core.launcher.WidgetPageLayout.ids(
                com.victorious.launch.core.launcher.WidgetPageLayout.decode(prefs.getString(space.key(KEY_WIDGET_PAGE), null)),
            )
        }

    /** Per-app icon (from any installed pack) and label edits. Not secret; kept in launcher prefs. */
    fun iconOverrides(): Map<String, com.victorious.launch.core.launcher.IconOverride> =
        com.victorious.launch.core.launcher.IconOverrides.decode(prefs.getString(KEY_ICON_OVERRIDES, null))

    fun setIconOverride(packageName: String, override: com.victorious.launch.core.launcher.IconOverride?) {
        val next = com.victorious.launch.core.launcher.IconOverrides.set(iconOverrides(), packageName, override)
        prefs.edit().putString(KEY_ICON_OVERRIDES, com.victorious.launch.core.launcher.IconOverrides.encode(next)).apply()
    }

    /** Per-icon swipe-up actions on the home workspace (package -> binding). */
    fun iconSwipes(): Map<String, GestureBinding> =
        com.victorious.launch.core.launcher.IconSwipes.decode(prefs.getString(KEY_ICON_SWIPES, null))

    fun setIconSwipe(packageName: String, binding: GestureBinding) {
        val next = com.victorious.launch.core.launcher.IconSwipes.set(iconSwipes(), packageName, binding)
        prefs.edit().putString(KEY_ICON_SWIPES, com.victorious.launch.core.launcher.IconSwipes.encode(next)).apply()
    }

    /** At a Glance strip on the first home page. On by default; needs no permission. */
    fun isGlanceEnabled(): Boolean = prefs.getBoolean(KEY_GLANCE, true)

    fun setGlanceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GLANCE, enabled).apply()
    }

    /** Next calendar event in the strip. Off by default; also needs READ_CALENDAR. */
    fun isGlanceCalendarEnabled(): Boolean = prefs.getBoolean(KEY_GLANCE_CALENDAR, false)

    fun setGlanceCalendarEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GLANCE_CALENDAR, enabled).apply()
    }

    /** Contacts in drawer search. Off by default; also needs READ_CONTACTS. */
    fun isSearchContactsEnabled(): Boolean = prefs.getBoolean(KEY_SEARCH_CONTACTS, false)

    fun setSearchContactsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEARCH_CONTACTS, enabled).apply()
    }

    /** App shortcuts in drawer search. On by default; needs VictorLaunch to be the default home app. */
    fun isSearchShortcutsEnabled(): Boolean = prefs.getBoolean(KEY_SEARCH_SHORTCUTS, true)

    fun setSearchShortcutsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEARCH_SHORTCUTS, enabled).apply()
    }

    /** Rank search results by what you open. On by default; counts stay on the phone and are never exported. */
    fun isRankByUseEnabled(): Boolean = prefs.getBoolean(KEY_RANK_BY_USE, true)

    fun setRankByUseEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RANK_BY_USE, enabled).apply()
        if (!enabled) clearUsage()
    }

    @Synchronized
    fun recordUse(key: String) {
        if (!isRankByUseEnabled()) return
        val next = com.victorious.launch.core.search.UsageRank.record(usage(), key, System.currentTimeMillis())
        prefs.edit().putString(KEY_USAGE, com.victorious.launch.core.search.UsageRank.encode(next)).apply()
    }

    /** Search-score points for [key]; 0 when ranking by use is off. */
    fun usageBoost(key: String): Int =
        if (!isRankByUseEnabled()) 0 else com.victorious.launch.core.search.UsageRank.boost(usage(), key, System.currentTimeMillis())

    /** Reads the scores once and returns a lookup, for ranking a whole result list. */
    fun usageBooster(): (String) -> Int {
        if (!isRankByUseEnabled()) return { 0 }
        val snapshot = usage()
        val now = System.currentTimeMillis()
        return { key -> com.victorious.launch.core.search.UsageRank.boost(snapshot, key, now) }
    }

    /** Components of the most opened apps, strongest first; empty when ranking by use is off. */
    fun mostUsedComponents(limit: Int): List<String> {
        if (!isRankByUseEnabled()) return emptyList()
        return com.victorious.launch.core.search.UsageRank.top(usage(), "app:", System.currentTimeMillis(), limit)
    }

    fun clearUsage() {
        prefs.edit().remove(KEY_USAGE).apply()
    }

    private fun usage(): Map<String, com.victorious.launch.core.search.UsageScore> =
        com.victorious.launch.core.search.UsageRank.decode(prefs.getString(KEY_USAGE, null))

    /** System settings pages in drawer search. On by default; needs no permission. */
    fun isSearchSettingsEnabled(): Boolean = prefs.getBoolean(KEY_SEARCH_SETTINGS, true)

    fun setSearchSettingsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEARCH_SETTINGS, enabled).apply()
    }

    /** Your own named links for drawer search. */
    fun customShortcuts(): List<com.victorious.launch.core.search.CustomShortcut> =
        com.victorious.launch.core.search.CustomShortcuts.decode(prefs.getString(KEY_CUSTOM_SHORTCUTS, null))

    fun setCustomShortcuts(list: List<com.victorious.launch.core.search.CustomShortcut>) {
        prefs.edit().putString(KEY_CUSTOM_SHORTCUTS, com.victorious.launch.core.search.CustomShortcuts.encode(list)).apply()
    }

    /** Keys of home folders in swipe mode (tap opens the first app, swipe up opens the folder). */
    fun swipeFolders(): Set<String> =
        com.victorious.launch.core.launcher.SwipeFolders.decode(prefs.getString(KEY_SWIPE_FOLDERS, null))

    fun setSwipeFolders(keys: Set<String>) {
        prefs.edit().putString(KEY_SWIPE_FOLDERS, com.victorious.launch.core.launcher.SwipeFolders.encode(keys)).apply()
    }

    /** Fleet apps the user removed from the install lists, by package; see [com.victorious.launch.core.fleet.FleetListHides]. */
    fun fleetListHidden(): Set<String> =
        com.victorious.launch.core.fleet.FleetListHides.decode(prefs.getString(KEY_FLEET_LIST_HIDDEN, null))

    fun setFleetListHidden(packages: Set<String>) {
        prefs.edit().putString(KEY_FLEET_LIST_HIDDEN, com.victorious.launch.core.fleet.FleetListHides.encode(packages)).apply()
    }

    fun lastFleetManifestJson(): String? = prefs.getString(KEY_FLEET_MANIFEST, null)?.ifBlank { null }

    fun setLastFleetManifestJson(json: String?) {
        prefs.edit().putString(KEY_FLEET_MANIFEST, json.orEmpty()).apply()
    }


    fun themeExtraPins(): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        sharePins().forEach { (pkg, certs) -> out[pkg] = certs.toMutableList() }
        pairedController()?.let { row ->
            val list = out.getOrPut(row.packageName) { mutableListOf() }
            if (row.certSha256 !in list) list.add(row.certSha256)
        }
        return out
    }

    fun register(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    data class Pairing(val packageName: String, val certSha256: String)

    companion object {
        const val SHELF_LIMIT = 1000
        private val localPanels = setOf(SpacePanel.SEARCH, SpacePanel.SHELF, SpacePanel.DEVELOPER_TOOLS)
        private const val PREFS = "launcher"
        private const val PAIRING = "pairing"
        private const val KEY_NODE_ID = "node_id"
        private const val KEY_EXTERNAL = "external_control_enabled"
        // Was "controller_full_control" (default ON) before ask-first; the old key is ignored on purpose.
        private const val KEY_CONTROLLER_FULL = "controller_always_allow"
        private const val KEY_SHIZUKU = "shizuku_enabled"
        private const val KEY_MODS_MASTER = "mods_master_enabled"
        private const val KEY_NET_MONITOR = "network_monitor_enabled"
        private const val KEY_TRACKPAD_PAGE = "trackpad_page_enabled"
        private const val KEY_TRACKPAD_SENSITIVITY = "trackpad_sensitivity_pct"
        private const val KEY_TRACKPAD_ACCEL = "trackpad_acceleration_pct"
        private const val KEY_ADD_ONS = "add_ons"
        private const val KEY_NET_BLOCK_2G = "network_block_2g"
        private const val KEY_NET_LOCK_LTE_NR = "network_lock_lte_nr"
        private const val KEY_NET_AUTO_RECOVER = "network_auto_recover"
        private const val KEY_BATTERY_ALERT = "battery_alert_enabled"
        private const val KEY_BATTERY_ALERT_PCT = "battery_alert_pct"
        private const val KEY_BATTERY_ALERT_ARMED = "battery_alert_armed"

        private fun modKey(tool: ModsTool): String = "mods_tool_${tool.id}"
        private const val KEY_GESTURES = "home_gestures"
        private const val KEY_DRAWER_TABS = "drawer_tabs"
        private const val KEY_CATEGORY_OVERRIDES = "drawer_category_overrides"
        private const val KEY_PER_APP_PROFILES = "per_app_settings"
        private const val KEY_PER_APP_PENDING = "per_app_settings_pending"
        private const val KEY_SHOW_HIDDEN = "drawer_show_hidden"
        private const val KEY_LAST_WORKING = "spaces.recovery.last_working"
        private const val KEY_LAST_WORKING_HELD = "spaces.recovery.last_working_held"
        private const val KEY_STARTUP_PENDING = "spaces.recovery.startup_pending"
        private const val KEY_STARTUP_FAILURES = "spaces.recovery.startup_failures"
        private const val KEY_STARTUP_LAST_FAILURE = "spaces.recovery.startup_last_failure_ms"
        private const val KEY_SAFE_STARTUP = "spaces.recovery.safe_startup"
        private const val KEY_DOCK = "dock"
        private const val KEY_WORKSPACE = "workspace"
        private const val KEY_HIDDEN = "hidden"
        private const val KEY_LOCKED = "locked"
        private const val KEY_LOCKED_FOLDERS = "locked_folders"
        private const val KEY_ISLAND_LOCKED = "island_tab_locked"
        private const val KEY_ISLAND_HIDDEN = "island_hidden"
        private const val KEY_GRID = "grid"
        private const val KEY_HOME_LAYOUT = "home_layout"
        private const val KEY_PAIRED_PKG = "controller_package"
        private const val KEY_PAIRED_CERT = "controller_cert_sha256"
        private const val KEY_ICON_PACK = "icon_pack_package"
        private const val KEY_SHARE_PINS = "share_target_pins"
        private const val KEY_THEME_MODE = "fleet_theme_mode"
        private const val KEY_ICON_STYLE = "fleet_icon_style"
        private const val KEY_THEME_UPDATED = "fleet_theme_updated_at"
        private const val KEY_FLEET_MANIFEST = "fleet_manifest_json"
        private const val KEY_FLEET_LIST_HIDDEN = "fleet_list_hidden"
        private const val KEY_NOTIF_BADGES = "notification_badges_enabled"
        private const val KEY_SEARCH_SHORTCUTS = "search_shortcuts_enabled"
        private const val KEY_RANK_BY_USE = "search_rank_by_use"
        private const val KEY_USAGE = "search_usage_scores"
        private const val KEY_SEARCH_SETTINGS = "search_settings_enabled"
        private const val KEY_DOCK_WIDGET = "dock_widget_id"
        private const val KEY_WIDGET_PAGE = "widget_page"
        private const val KEY_ICON_OVERRIDES = "icon_overrides"
        private const val KEY_SEARCH_CALC = "search_calculator_enabled"
        private const val KEY_SEARCH_WEB = "search_web_fallback_enabled"
        private const val KEY_SEARCH_ENGINE = "search_web_engine"
        private const val KEY_SEARCH_CUSTOM = "search_web_custom_template"
        private const val KEY_ICON_SWIPES = "icon_swipe_actions"
        private const val KEY_CUSTOM_SHORTCUTS = "custom_search_shortcuts"
        private const val KEY_SWIPE_FOLDERS = "swipe_folders"
        private const val KEY_GLANCE = "glance_enabled"
        private const val KEY_GLANCE_CALENDAR = "glance_calendar_enabled"
        private const val KEY_SEARCH_CONTACTS = "search_contacts_enabled"
        private const val KEY_AUTO_ADD_NEW_APPS = "auto_add_new_apps"
        private const val KEY_AUTO_ADD_WATERMARK = "auto_add_new_apps_watermark_ms"
        private const val KEY_SETUP_STATE = "setup_guide_state"
        private const val KEY_SETUP_SKIPPED = "setup_guide_skipped"
        private const val KEY_THEME_SCHEDULE = "fleet_theme_schedule"
        private const val KEY_GUEST_MODE = "guest_mode"
        /** Keys whose change should restyle home's window (status bar). */
        val LOOK_KEYS: Set<String> = setOf(KEY_HOME_LAYOUT)
        val THEME_KEYS: Set<String> = setOf(KEY_THEME_MODE, KEY_ICON_STYLE, KEY_ICON_PACK, KEY_THEME_UPDATED, KEY_THEME_SCHEDULE)
    }
}
