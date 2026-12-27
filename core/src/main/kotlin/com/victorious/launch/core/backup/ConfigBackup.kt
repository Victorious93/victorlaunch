package com.victorious.launch.core.backup

import com.victorious.launch.core.bridge.LayoutPatch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

enum class BackupConflictPolicy {
    SKIP,
    OVERWRITE,
    MERGE_BY_ID,
    ;

    val wire: String
        get() =
            when (this) {
                SKIP -> "skip"
                OVERWRITE -> "overwrite"
                MERGE_BY_ID -> "merge-by-id"
            }

    companion object {
        fun fromWire(raw: String?): BackupConflictPolicy =
            when (raw) {
                "overwrite" -> OVERWRITE
                "merge-by-id" -> MERGE_BY_ID
                else -> SKIP
            }
    }
}

data class LauncherPreferences(
    val schemaVersion: Int = SCHEMA_VERSION,
    val dock: List<String> = emptyList(),
    val workspace: List<WorkspaceItem> = emptyList(),
    val hiddenPackages: List<String> = emptyList(),
    val lockedPackages: List<String> = emptyList(),
    val lockedFolders: List<String> = emptyList(),
    val islandTabLocked: Boolean = false,
    val gridColumns: Int = 4,
    val externalControlEnabled: Boolean = false,
    val pairedControllerPackage: String? = null,
    /**
     * Your own drawer tabs. Null means "not loaded" (most readers skip them to stay cheap): an
     * import then leaves the phone's tabs alone, and an export leaves them out.
     */
    val drawerTabs: List<com.victorious.launch.core.launcher.DrawerTab>? = null,
    /** Per-app icon and name edits (package to edit). Null means not loaded, like [drawerTabs]. */
    val iconOverrides: Map<String, com.victorious.launch.core.launcher.IconOverride>? = null,
    /** Per-app swipe-up actions (package to action). Null means not loaded, like [drawerTabs]. */
    val iconSwipes: Map<String, com.victorious.launch.core.launcher.GestureBinding>? = null,
    /** Home gestures and headset triggers you changed. Null means not loaded, like [drawerTabs]. */
    val gestures: Map<com.victorious.launch.core.launcher.HomeGesture, com.victorious.launch.core.launcher.GestureBinding>? = null,
    /** Your own named search shortcuts. Null means not loaded, like [drawerTabs]. */
    val customShortcuts: List<com.victorious.launch.core.search.CustomShortcut>? = null,
    /** Dock, icon, label, drawer and page settings. Null means not loaded, like [drawerTabs]. */
    val homeLook: com.victorious.launch.core.launcher.HomeLayoutConfig? = null,
    /** Drawer categories you picked per app (package to category). Null means not loaded, like [drawerTabs]. */
    val categoryOverrides: Map<String, com.victorious.launch.core.launcher.AppCategory>? = null,
) {
    companion object {
        const val SCHEMA_VERSION = 1
    }
}

data class WorkspaceItem(
    val packageName: String,
    val x: Int,
    val y: Int,
    val kind: String = KIND_APP,
    val page: Int = 0,
    val folderId: String? = null,
    val title: String? = null,
    val children: List<String> = emptyList(),
    val widgetId: Int? = null,
    val spanX: Int = 1,
    val spanY: Int = 1,
    /**
     * True when [x] and [y] are the cell this item is drawn in (a page whose widget was moved or
     * resized by cells). False: the page lays items out in list order and x/y are only a hint.
     */
    val placed: Boolean = false,
) {
    companion object {
        const val KIND_APP = "app"
        const val KIND_FOLDER = "folder"
        const val KIND_WIDGET = "widget"
    }

    fun itemId(): String =
        when (kind) {
            KIND_FOLDER -> folderId ?: "folder-$x-$y-$page"
            KIND_WIDGET -> "widget-${widgetId ?: "$page-$x-$y"}"
            else -> "app-$packageName-$page-$x-$y"
        }
}

data class ImportReport(
    val dryRun: Boolean,
    val wouldWrite: Boolean,
    val applied: Boolean,
    val notes: List<String>,
    val preferences: LauncherPreferences?,
)

class ForbiddenBackupContentException(message: String) : Exception(message)

object ConfigBackupCodec {
    /**
     * Cells match the bridge's `layout.set` ([LayoutPatch]). Pages go to 31
     * because `WorkspacePages.nextEmptySlot` fills up to 32 pages, so a real
     * layout can use them; anything past that only comes from a damaged file.
     */
    val CELL_RANGE = 0..11
    val PAGE_RANGE = 0..31
    val SPAN_RANGE = 1..6
    const val MAX_PACKAGE_LIST = 1000
    const val MAX_DRAWER_TABS = 20
    const val MAX_TAB_ID = 64
    private const val DEFAULT_GRID_COLUMNS = 4
    private val KNOWN_KINDS = setOf(WorkspaceItem.KIND_APP, WorkspaceItem.KIND_FOLDER, WorkspaceItem.KIND_WIDGET)

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val FORBIDDEN =
        Regex(
            """(?i)(password|api[_-]?key|api[_-]?token|token|secret|code[_-]?word|whitelist|signing[_-]?key|private[_-]?key|keystore|twilio|authToken|numberPool)""",
        )

    private val REMOTE_COMMAND_TRUE =
        Regex(""""externalControlEnabled"\s*:\s*true""")

    private val CONTROLLER_FULL_TRUE =
        Regex(""""controllerFullControl(?:Enabled)?"\s*:\s*true""")

    private val MODS_TRUE =
        Regex("""(?i)"[^"]*mods[^"]*"\s*:\s*true""")

    private val NETWORK_TRUE =
        Regex("""(?i)"[^"]*network[^"]*"\s*:\s*true""")

    fun exportJson(prefs: LauncherPreferences): String {
        val forced = prefs.copy(externalControlEnabled = false)
        val text = json.encodeToString(JsonObject.serializer(), encode(forced))
        scan(text)
        return text
    }

    fun decode(text: String): LauncherPreferences = decodeWithNotes(text).first

    /**
     * Same as [decode], plus notes for what a damaged or hand-edited file
     * contained that was left out: workspace items outside the grid the
     * bridge also enforces ([LayoutPatch]), entries that are not strings,
     * and lists past the bridge limits.
     */
    fun decodeWithNotes(text: String): Pair<LauncherPreferences, List<String>> {
        scan(text)
        val root = json.parseToJsonElement(text) as? JsonObject
            ?: throw ForbiddenBackupContentException("backup is not a JSON object")
        val notes = mutableListOf<String>()
        return decode(root, notes) to notes
    }

    fun encode(prefs: LauncherPreferences): JsonObject =
        buildJsonObject {
            put("schemaVersion", prefs.schemaVersion)
            put(
                "dock",
                JsonArray(prefs.dock.map { JsonPrimitive(it) }),
            )
            put(
                "workspace",
                JsonArray(
                    prefs.workspace.map {
                        buildJsonObject {
                            put("packageName", it.packageName)
                            put("x", it.x)
                            put("y", it.y)
                            put("kind", it.kind)
                            put("page", it.page)
                            if (it.folderId != null) put("folderId", it.folderId)
                            if (it.title != null) put("title", it.title)
                            if (it.children.isNotEmpty()) {
                                put("children", JsonArray(it.children.map { child -> JsonPrimitive(child) }))
                            }
                            if (it.widgetId != null) put("widgetId", it.widgetId)
                            put("spanX", it.spanX)
                            put("spanY", it.spanY)
                            if (it.placed) put("placed", true)
                        }
                    },
                ),
            )
            put("hiddenPackages", JsonArray(prefs.hiddenPackages.map { JsonPrimitive(it) }))
            put("lockedPackages", JsonArray(prefs.lockedPackages.map { JsonPrimitive(it) }))
            put("lockedFolders", JsonArray(prefs.lockedFolders.map { JsonPrimitive(it) }))
            put("islandTabLocked", prefs.islandTabLocked)
            put("gridColumns", prefs.gridColumns)
            // Never persist a live remote.command / external-control ON flag.
            put("externalControlEnabled", false)
            if (prefs.pairedControllerPackage != null) {
                put("pairedControllerPackage", prefs.pairedControllerPackage)
            }
            // Package names go in values, not keys: field names are what scan() checks for secrets.
            prefs.iconOverrides?.let { all ->
                put(
                    "iconOverrides",
                    JsonArray(
                        all.toSortedMap().mapNotNull { (pkg, o) ->
                            val c = com.victorious.launch.core.launcher.IconOverrides.clean(o) ?: return@mapNotNull null
                            buildJsonObject {
                                put("package", pkg)
                                if (c.packPackage != null) put("packPackage", c.packPackage)
                                if (c.drawable != null) put("drawable", c.drawable)
                                if (c.label != null) put("label", c.label)
                            }
                        },
                    ),
                )
            }
            prefs.categoryOverrides?.let { all ->
                put(
                    "categoryOverrides",
                    JsonArray(
                        all.toSortedMap().filterKeys { PACKAGE_NAME.matches(it) }.map { (pkg, c) ->
                            buildJsonObject {
                                put("package", pkg)
                                put("category", c.name)
                            }
                        },
                    ),
                )
            }
            prefs.iconSwipes?.let { all ->
                put(
                    "iconSwipes",
                    JsonArray(
                        all.toSortedMap().filterValues { com.victorious.launch.core.launcher.IconSwipes.isUsable(it) }.map { (pkg, b) ->
                            buildJsonObject {
                                put("package", pkg)
                                put("action", b.action.name)
                                if (b.packageName != null) put("target", b.packageName)
                            }
                        },
                    ),
                )
            }
            prefs.gestures?.let { all ->
                put(
                    "gestures",
                    JsonArray(
                        all.entries.sortedBy { it.key.ordinal }.filter { (g, b) -> gestureUsable(g, b) }.map { (g, b) ->
                            buildJsonObject {
                                put("gesture", g.name)
                                put("action", b.action.name)
                                if (b.packageName != null) put("target", b.packageName)
                            }
                        },
                    ),
                )
            }
            prefs.customShortcuts?.let { all ->
                put(
                    "customShortcuts",
                    JsonArray(
                        shortcutsForExport(all).map { sc ->
                            buildJsonObject {
                                put("name", sc.name.trim())
                                put("link", sc.link.trim())
                            }
                        },
                    ),
                )
            }
            prefs.homeLook?.let { look ->
                put(
                    "homeLook",
                    buildJsonObject {
                        look.clamped().encode().split(';').forEach { kv ->
                            val i = kv.indexOf('=')
                            if (i > 0) put(kv.substring(0, i), kv.substring(i + 1))
                        }
                    },
                )
            }
            prefs.drawerTabs?.let { tabs ->
                put(
                    "drawerTabs",
                    JsonArray(
                        tabs.map { t ->
                            buildJsonObject {
                                put("id", t.id)
                                put("title", t.title)
                                put("packages", JsonArray(t.packages.map { JsonPrimitive(it) }))
                            }
                        },
                    ),
                )
            }
        }

    fun decode(obj: JsonObject): LauncherPreferences = decode(obj, mutableListOf())

    private fun decode(obj: JsonObject, notes: MutableList<String>): LauncherPreferences {
        scan(obj.toString())
        val schema = primitive(obj["schemaVersion"])?.toIntOrNull() ?: 1
        if (schema != LauncherPreferences.SCHEMA_VERSION) {
            throw ForbiddenBackupContentException("unknown schemaVersion $schema")
        }
        return LauncherPreferences(
            schemaVersion = schema,
            dock = capped(stringList(obj["dock"], "dock", notes), LayoutPatch.MAX_DOCK, "dock", notes),
            workspace = workspaceList(obj["workspace"], notes),
            hiddenPackages = capped(stringList(obj["hiddenPackages"], "hiddenPackages", notes), MAX_PACKAGE_LIST, "hiddenPackages", notes),
            lockedPackages = capped(stringList(obj["lockedPackages"], "lockedPackages", notes), MAX_PACKAGE_LIST, "lockedPackages", notes),
            lockedFolders = capped(stringList(obj["lockedFolders"], "lockedFolders", notes), MAX_PACKAGE_LIST, "lockedFolders", notes),
            islandTabLocked = primitive(obj["islandTabLocked"]).toBoolean(),
            gridColumns = gridColumns(primitive(obj["gridColumns"]), notes),
            externalControlEnabled = false,
            pairedControllerPackage = primitive(obj["pairedControllerPackage"]),
            drawerTabs = if (obj.containsKey("drawerTabs")) drawerTabList(obj["drawerTabs"], notes) else null,
            iconOverrides = if (obj.containsKey("iconOverrides")) iconOverrideMap(obj["iconOverrides"], notes) else null,
            iconSwipes = if (obj.containsKey("iconSwipes")) iconSwipeMap(obj["iconSwipes"], notes) else null,
            gestures = if (obj.containsKey("gestures")) gestureMap(obj["gestures"], notes) else null,
            customShortcuts = if (obj.containsKey("customShortcuts")) shortcutList(obj["customShortcuts"], notes) else null,
            homeLook = if (obj.containsKey("homeLook")) homeLook(obj["homeLook"], notes) else null,
            categoryOverrides = if (obj.containsKey("categoryOverrides")) categoryOverrideMap(obj["categoryOverrides"], notes) else null,
        )
    }

    fun import(
        live: LauncherPreferences,
        incomingJson: String,
        dryRun: Boolean,
        policy: BackupConflictPolicy,
        confirmed: Boolean,
    ): ImportReport {
        // decode() always forces the flag off; inspect the raw payload so we
        // still record that a true value was ignored.
        val incomingRequestedRemote = REMOTE_COMMAND_TRUE.containsMatchIn(incomingJson)
        val incomingRequestedControllerFull = CONTROLLER_FULL_TRUE.containsMatchIn(incomingJson)
        val incomingRequestedMods = MODS_TRUE.containsMatchIn(incomingJson)
        val incomingRequestedNetwork = NETWORK_TRUE.containsMatchIn(incomingJson)
        val (incoming, decodeNotes) = decodeWithNotes(incomingJson)
        val merged =
            when (policy) {
                BackupConflictPolicy.SKIP ->
                    live.copy(
                        dock = live.dock.ifEmpty { incoming.dock },
                        workspace = live.workspace.ifEmpty { incoming.workspace },
                        hiddenPackages = unionSkip(live.hiddenPackages, incoming.hiddenPackages),
                        lockedPackages = unionSkip(live.lockedPackages, incoming.lockedPackages),
                        lockedFolders = unionSkip(live.lockedFolders, incoming.lockedFolders),
                        drawerTabs = live.drawerTabs?.let { mine -> mine.ifEmpty { incoming.drawerTabs ?: mine } },
                        iconOverrides = live.iconOverrides?.let { mine -> mine.ifEmpty { incoming.iconOverrides ?: mine } },
                        iconSwipes = live.iconSwipes?.let { mine -> mine.ifEmpty { incoming.iconSwipes ?: mine } },
                        gestures = live.gestures?.let { mine -> mine.ifEmpty { incoming.gestures ?: mine } },
                        customShortcuts = live.customShortcuts?.let { mine -> mine.ifEmpty { incoming.customShortcuts ?: mine } },
                        homeLook = live.homeLook,
                        categoryOverrides = live.categoryOverrides?.let { mine -> mine.ifEmpty { incoming.categoryOverrides ?: mine } },
                    )
                BackupConflictPolicy.OVERWRITE ->
                    incoming.copy(
                        externalControlEnabled = false,
                        drawerTabs = live.drawerTabs?.let { mine -> incoming.drawerTabs ?: mine },
                        iconOverrides = live.iconOverrides?.let { mine -> incoming.iconOverrides ?: mine },
                        iconSwipes = live.iconSwipes?.let { mine -> incoming.iconSwipes ?: mine },
                        gestures = live.gestures?.let { mine -> incoming.gestures ?: mine },
                        customShortcuts = live.customShortcuts?.let { mine -> incoming.customShortcuts ?: mine },
                        homeLook = live.homeLook?.let { mine -> incoming.homeLook ?: mine },
                        categoryOverrides = live.categoryOverrides?.let { mine -> incoming.categoryOverrides ?: mine },
                    )
                BackupConflictPolicy.MERGE_BY_ID ->
                    live.copy(
                        dock = mergeById(live.dock, incoming.dock),
                        workspace = mergeWorkspace(live.workspace, incoming.workspace),
                        hiddenPackages = mergeById(live.hiddenPackages, incoming.hiddenPackages),
                        lockedPackages = mergeById(live.lockedPackages, incoming.lockedPackages),
                        lockedFolders = mergeById(live.lockedFolders, incoming.lockedFolders),
                        islandTabLocked = live.islandTabLocked,
                        gridColumns = live.gridColumns,
                        pairedControllerPackage = live.pairedControllerPackage ?: incoming.pairedControllerPackage,
                        drawerTabs =
                            live.drawerTabs?.let { mine ->
                                val ids = mine.map { it.id }.toSet()
                                (mine + incoming.drawerTabs.orEmpty().filterNot { it.id in ids }).take(MAX_DRAWER_TABS)
                            },
                        // Yours win; the file only fills apps you haven't edited.
                        iconOverrides = live.iconOverrides?.let { mine -> incoming.iconOverrides.orEmpty() + mine },
                        iconSwipes = live.iconSwipes?.let { mine -> incoming.iconSwipes.orEmpty() + mine },
                        gestures = live.gestures?.let { mine -> incoming.gestures.orEmpty() + mine },
                        customShortcuts =
                            live.customShortcuts?.let { mine ->
                                val names = mine.map { it.name.lowercase() }.toSet()
                                (mine + incoming.customShortcuts.orEmpty().filterNot { it.name.lowercase() in names })
                                    .take(com.victorious.launch.core.search.CustomShortcuts.MAX)
                            },
                        // Like grid columns, merge keeps how your home looks.
                        homeLook = live.homeLook,
                        // Yours win; the file only fills apps you haven't sorted.
                        categoryOverrides = live.categoryOverrides?.let { mine -> incoming.categoryOverrides.orEmpty() + mine },
                    )
            }.let { out ->
                // A file never locks or unlocks your home layout; that switch stays in Settings.
                out.copy(
                    externalControlEnabled = false,
                    homeLook = out.homeLook?.let { look -> look.copy(layoutLocked = live.homeLook?.layoutLocked ?: false) },
                )
            }

        val notes = decodeNotes.toMutableList()
        if (incomingRequestedRemote) {
            notes.add("incoming externalControlEnabled was ignored; remote.command stays off")
        }
        if (incomingRequestedControllerFull) {
            notes.add("incoming controller full-control flag was ignored; kill switch is not set by backup")
        }
        if (incomingRequestedMods) {
            notes.add("incoming Mods flags were ignored; Mods stays off until enabled on the device")
        }
        if (incomingRequestedNetwork) {
            notes.add("incoming Network Monitor flags were ignored; the monitor stays off until enabled on the device")
        }
        notes.add("conflictPolicy=${policy.wire}")
        if (dryRun) {
            return ImportReport(
                dryRun = true,
                wouldWrite = true,
                applied = false,
                notes = notes + "dryRun: no write",
                preferences = merged,
            )
        }
        if (!confirmed) {
            return ImportReport(
                dryRun = false,
                wouldWrite = true,
                applied = false,
                notes = notes + "confirmation_required",
                preferences = merged,
            )
        }
        return ImportReport(
            dryRun = false,
            wouldWrite = true,
            applied = true,
            notes = notes,
            preferences = merged,
        )
    }

    /**
     * Refuses a payload that carries a secret. Field names are checked against [FORBIDDEN], and
     * values against known token shapes ([SECRET_VALUE]). Values are not checked by word, because
     * package names and titles you typed are values: "com.agilebits.onepassword" or a folder
     * called "Secret" are not secrets and used to make export and import fail. Text that isn't a
     * JSON object is checked as a whole, as before.
     */
    fun scan(text: String) {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull()
        if (root == null) {
            if (FORBIDDEN.containsMatchIn(text)) throw ForbiddenBackupContentException("backup payload contains a forbidden name")
            return
        }
        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject ->
                    el.forEach { (key, value) ->
                        if (FORBIDDEN.containsMatchIn(key)) throw ForbiddenBackupContentException("backup payload contains a forbidden name")
                        walk(value)
                    }
                is JsonArray -> el.forEach { walk(it) }
                is JsonPrimitive ->
                    if (el.isString && SECRET_VALUE.containsMatchIn(el.content)) {
                        throw ForbiddenBackupContentException("backup payload contains a value that looks like a token")
                    }
            }
        }
        walk(root)
    }

    /** Value shapes that are credentials whatever field they sit in (GitHub tokens, PEM keys). */
    private val SECRET_VALUE =
        Regex("""(^|\s)(gh[pousr]_[A-Za-z0-9]{6,}|github_pat_[A-Za-z0-9_]{6,})|-----BEGIN [A-Z ]*PRIVATE KEY-----""")

    /** Content of a JSON primitive, or null for absent, null, objects and arrays. */
    private fun primitive(el: JsonElement?): String? = (el as? JsonPrimitive)?.contentOrNull

    private fun gridColumns(raw: String?, notes: MutableList<String>): Int {
        val n = raw?.toIntOrNull() ?: return DEFAULT_GRID_COLUMNS
        if (n in LayoutPatch.GRID_RANGE) return n
        val fixed = n.coerceIn(LayoutPatch.GRID_RANGE.first, LayoutPatch.GRID_RANGE.last)
        notes.add("gridColumns $n is outside ${LayoutPatch.GRID_RANGE.first}..${LayoutPatch.GRID_RANGE.last}; using $fixed")
        return fixed
    }

    private fun stringList(el: JsonElement?, field: String, notes: MutableList<String>): List<String> {
        if (el !is JsonArray) return emptyList()
        val kept = el.mapNotNull { primitive(it)?.takeIf { s -> s.isNotBlank() } }
        val skipped = el.size - kept.size
        if (skipped > 0) notes.add("$field: skipped $skipped entries that were not names")
        return kept
    }

    /** Icon and name edits from a backup, cleaned the way the editor cleans them; up to [MAX_PACKAGE_LIST]. */
    /** Category picks from a backup: app names and known categories only; a repeat keeps the first. */
    private fun categoryOverrideMap(el: JsonElement?, notes: MutableList<String>): Map<String, com.victorious.launch.core.launcher.AppCategory> {
        if (el !is JsonArray) return emptyMap()
        var dropped = 0
        val out = LinkedHashMap<String, com.victorious.launch.core.launcher.AppCategory>()
        el.forEach { item ->
            val obj = item as? JsonObject
            val pkg = primitive(obj?.get("package"))?.trim()
            val cat = com.victorious.launch.core.launcher.AppCategory.entries.firstOrNull { it.name == primitive(obj?.get("category")) }
            if (pkg.isNullOrEmpty() || !PACKAGE_NAME.matches(pkg) || cat == null || out.containsKey(pkg) || out.size >= MAX_PACKAGE_LIST) {
                dropped++
            } else {
                out[pkg] = cat
            }
        }
        if (dropped > 0) notes.add("categoryOverrides: skipped $dropped entries with an unknown category, a repeat or not an app name")
        return out
    }

    private fun iconOverrideMap(el: JsonElement?, notes: MutableList<String>): Map<String, com.victorious.launch.core.launcher.IconOverride> {
        if (el !is JsonArray) return emptyMap()
        var dropped = 0
        val out = LinkedHashMap<String, com.victorious.launch.core.launcher.IconOverride>()
        el.forEach { item ->
            val obj = item as? JsonObject
            val pkg = primitive(obj?.get("package"))?.trim()
            val cleaned =
                obj?.let {
                    com.victorious.launch.core.launcher.IconOverrides.clean(
                        com.victorious.launch.core.launcher.IconOverride(primitive(it["packPackage"]), primitive(it["drawable"]), primitive(it["label"])),
                    )
                }
            if (pkg.isNullOrEmpty() || !PACKAGE_NAME.matches(pkg) || cleaned == null || out.containsKey(pkg) || out.size >= MAX_PACKAGE_LIST) {
                dropped++
            } else {
                out[pkg] = cleaned
            }
        }
        if (dropped > 0) notes.add("iconOverrides: skipped $dropped entries that were empty, repeated or not app names")
        return out
    }

    /** Swipe-up actions from a backup: only the actions the icon editor offers; up to [MAX_PACKAGE_LIST]. */
    private fun iconSwipeMap(el: JsonElement?, notes: MutableList<String>): Map<String, com.victorious.launch.core.launcher.GestureBinding> {
        if (el !is JsonArray) return emptyMap()
        var dropped = 0
        val out = LinkedHashMap<String, com.victorious.launch.core.launcher.GestureBinding>()
        el.forEach { item ->
            val obj = item as? JsonObject
            val pkg = primitive(obj?.get("package"))?.trim()
            val action = com.victorious.launch.core.launcher.IconSwipes.ACTIONS.firstOrNull { it.name == primitive(obj?.get("action")) }
            val target = primitive(obj?.get("target"))?.trim()?.takeIf { PACKAGE_NAME.matches(it) }
            val binding =
                action?.let {
                    com.victorious.launch.core.launcher.GestureBinding(it, if (it == com.victorious.launch.core.launcher.GestureAction.LAUNCH_APP) target else null)
                }
            if (pkg.isNullOrEmpty() || !PACKAGE_NAME.matches(pkg) || binding == null ||
                !com.victorious.launch.core.launcher.IconSwipes.isUsable(binding) || out.containsKey(pkg) || out.size >= MAX_PACKAGE_LIST
            ) {
                dropped++
            } else {
                out[pkg] = binding
            }
        }
        if (dropped > 0) notes.add("iconSwipes: skipped $dropped entries with an unknown action, a missing app or a repeat")
        return out
    }

    private fun gestureUsable(g: com.victorious.launch.core.launcher.HomeGesture, b: com.victorious.launch.core.launcher.GestureBinding): Boolean {
        val offered = g in com.victorious.launch.core.launcher.GestureMap.ASSIGNABLE || g in com.victorious.launch.core.launcher.GestureMap.HEADSET_TRIGGERS
        if (!offered || b.action !in com.victorious.launch.core.launcher.GestureMap.actionsFor(g)) return false
        return when (b.action) {
            com.victorious.launch.core.launcher.GestureAction.LAUNCH_APP -> b.packageName != null && PACKAGE_NAME.matches(b.packageName)
            com.victorious.launch.core.launcher.GestureAction.JUMP_TO_PAGE -> com.victorious.launch.core.launcher.GestureMap.pageOf(b) != null
            com.victorious.launch.core.launcher.GestureAction.APP_SHORTCUT -> com.victorious.launch.core.launcher.GestureMap.shortcutOf(b) != null
            else -> b.packageName == null
        }
    }

    /** True when [text] names a key, token or other secret (the same names a backup refuses as field names). */
    fun namesSecret(text: String): Boolean = FORBIDDEN.containsMatchIn(text)

    /** Your shortcuts as saved, minus any whose link names a key or token (it would leak into the file). */
    internal fun shortcutsForExport(all: List<com.victorious.launch.core.search.CustomShortcut>) =
        all.filter { com.victorious.launch.core.search.CustomShortcuts.isValid(it) && !FORBIDDEN.containsMatchIn(it.link) }
            .take(com.victorious.launch.core.search.CustomShortcuts.MAX)

    /** Gestures from a backup: only gestures and actions the gesture settings offer. */
    private fun gestureMap(
        el: JsonElement?,
        notes: MutableList<String>,
    ): Map<com.victorious.launch.core.launcher.HomeGesture, com.victorious.launch.core.launcher.GestureBinding> {
        if (el !is JsonArray) return emptyMap()
        var dropped = 0
        val out = LinkedHashMap<com.victorious.launch.core.launcher.HomeGesture, com.victorious.launch.core.launcher.GestureBinding>()
        el.forEach { item ->
            val obj = item as? JsonObject
            val g = com.victorious.launch.core.launcher.HomeGesture.entries.firstOrNull { it.name == primitive(obj?.get("gesture")) }
            val a = com.victorious.launch.core.launcher.GestureAction.entries.firstOrNull { it.name == primitive(obj?.get("action")) }
            val target = primitive(obj?.get("target"))?.trim()?.ifEmpty { null }
            val b =
                a?.let {
                    com.victorious.launch.core.launcher.GestureBinding(
                        it,
                        if (it in com.victorious.launch.core.launcher.GestureMap.TARGETED) target else null,
                    )
                }
            if (g == null || b == null || !gestureUsable(g, b) || out.containsKey(g)) dropped++ else out[g] = b
        }
        if (dropped > 0) notes.add("gestures: skipped $dropped entries with an unknown gesture or action, or a repeat")
        return out
    }

    /** Shortcuts from a backup, checked like the editor checks them; a repeated name keeps the first. */
    private fun shortcutList(el: JsonElement?, notes: MutableList<String>): List<com.victorious.launch.core.search.CustomShortcut> {
        if (el !is JsonArray) return emptyList()
        var dropped = 0
        val seen = HashSet<String>()
        val out = mutableListOf<com.victorious.launch.core.search.CustomShortcut>()
        el.forEach { item ->
            val obj = item as? JsonObject
            val sc =
                com.victorious.launch.core.search.CustomShortcut(
                    primitive(obj?.get("name"))?.trim().orEmpty(),
                    primitive(obj?.get("link"))?.trim().orEmpty(),
                )
            if (!com.victorious.launch.core.search.CustomShortcuts.isValid(sc) || !seen.add(sc.name.lowercase()) ||
                out.size >= com.victorious.launch.core.search.CustomShortcuts.MAX
            ) {
                dropped++
            } else {
                out += sc
            }
        }
        if (dropped > 0) notes.add("customShortcuts: skipped $dropped that were invalid, repeated or past ${com.victorious.launch.core.search.CustomShortcuts.MAX}")
        return out
    }

    /** Home look from a backup: unknown keys are ignored, bad values fall back, everything is clamped. */
    private fun homeLook(el: JsonElement?, notes: MutableList<String>): com.victorious.launch.core.launcher.HomeLayoutConfig? {
        val obj = el as? JsonObject
        if (obj == null) {
            notes.add("homeLook: not an object; left as it is")
            return null
        }
        val text = obj.entries.mapNotNull { (k, v) -> primitive(v)?.let { "$k=$it" } }.joinToString(";")
        return com.victorious.launch.core.launcher.HomeLayoutConfig.decode(text)
    }

    private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    /** Drawer tabs from a backup: up to [MAX_DRAWER_TABS], ids unique, titles cleaned, app lists capped. */
    private fun drawerTabList(el: JsonElement?, notes: MutableList<String>): List<com.victorious.launch.core.launcher.DrawerTab> {
        if (el !is JsonArray) return emptyList()
        var malformed = 0
        val seen = mutableSetOf<String>()
        val tabs =
            el.mapNotNull { item ->
                val obj = item as? JsonObject
                val id = primitive(obj?.get("id"))?.trim()?.take(MAX_TAB_ID)
                if (obj == null || id.isNullOrEmpty() || !seen.add(id)) {
                    malformed++
                    return@mapNotNull null
                }
                val title = com.victorious.launch.core.launcher.DrawerModel.cleanTabTitle(primitive(obj["title"]).orEmpty()).ifEmpty { "Tab" }
                val packages = capped(stringList(obj["packages"], "drawerTabs.packages", notes), MAX_PACKAGE_LIST, "drawerTabs.packages", notes)
                com.victorious.launch.core.launcher.DrawerTab(id, title, packages)
            }
        if (malformed > 0) notes.add("drawerTabs: skipped $malformed entries without a usable id")
        if (tabs.size > MAX_DRAWER_TABS) notes.add("drawerTabs: kept the first $MAX_DRAWER_TABS of ${tabs.size} tabs")
        return tabs.take(MAX_DRAWER_TABS)
    }

    private fun capped(list: List<String>, max: Int, field: String, notes: MutableList<String>): List<String> {
        val distinct = list.distinct()
        if (distinct.size <= max) return distinct
        notes.add("$field: kept the first $max of ${distinct.size} entries")
        return distinct.take(max)
    }

    private fun workspaceList(el: JsonElement?, notes: MutableList<String>): List<WorkspaceItem> {
        if (el !is JsonArray) return emptyList()
        var malformed = 0
        var outside = 0
        val items =
            el.mapNotNull { item ->
                val obj = item as? JsonObject
                if (obj == null) {
                    malformed++
                    return@mapNotNull null
                }
                val kind = primitive(obj["kind"]) ?: WorkspaceItem.KIND_APP
                val pkg = primitive(obj["packageName"]) ?: ""
                if (kind !in KNOWN_KINDS || (kind == WorkspaceItem.KIND_APP && pkg.isBlank())) {
                    malformed++
                    return@mapNotNull null
                }
                val x = intOr(obj["x"], 0)
                val y = intOr(obj["y"], 0)
                val page = intOr(obj["page"], 0)
                val spanX = intOr(obj["spanX"], 1)
                val spanY = intOr(obj["spanY"], 1)
                if (x !in CELL_RANGE || y !in CELL_RANGE || page !in PAGE_RANGE ||
                    spanX !in SPAN_RANGE || spanY !in SPAN_RANGE
                ) {
                    outside++
                    return@mapNotNull null
                }
                WorkspaceItem(
                    packageName = pkg,
                    x = x,
                    y = y,
                    kind = kind,
                    page = page,
                    folderId = primitive(obj["folderId"]),
                    title = primitive(obj["title"]),
                    children = (obj["children"] as? JsonArray)?.mapNotNull { primitive(it)?.takeIf { s -> s.isNotBlank() } } ?: emptyList(),
                    widgetId = primitive(obj["widgetId"])?.toIntOrNull(),
                    spanX = spanX,
                    spanY = spanY,
                    placed = primitive(obj["placed"]) == "true",
                )
            }
        if (malformed > 0) notes.add("workspace: skipped $malformed damaged or unknown items")
        if (outside > 0) {
            notes.add(
                "workspace: skipped $outside items placed outside pages " +
                    "${PAGE_RANGE.first}..${PAGE_RANGE.last}, cells ${CELL_RANGE.first}..${CELL_RANGE.last} " +
                    "or spans ${SPAN_RANGE.first}..${SPAN_RANGE.last}",
            )
        }
        if (items.size > LayoutPatch.MAX_WORKSPACE) {
            notes.add("workspace: kept the first ${LayoutPatch.MAX_WORKSPACE} of ${items.size} items")
            return items.take(LayoutPatch.MAX_WORKSPACE)
        }
        return items
    }

    private fun intOr(el: JsonElement?, default: Int): Int {
        val raw = primitive(el) ?: return default
        // A number too large for Int is out of range, not "absent".
        return raw.toIntOrNull() ?: if (raw.toBigIntegerOrNull() != null) Int.MIN_VALUE else default
    }

    private fun unionSkip(live: List<String>, incoming: List<String>): List<String> =
        (live + incoming.filterNot { it in live }).distinct()

    private fun mergeById(live: List<String>, incoming: List<String>): List<String> =
        (live + incoming.filterNot { it in live }).distinct()

    private fun mergeWorkspace(live: List<WorkspaceItem>, incoming: List<WorkspaceItem>): List<WorkspaceItem> {
        val liveIds = live.map { it.itemId() }.toSet()
        return live + incoming.filterNot { it.itemId() in liveIds }
    }
}
