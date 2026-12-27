package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ForbiddenBackupContentException
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.bridge.LayoutPatch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** One Space's home layout as a layout export carries it: dock, workspace (folders included) and pages. */
data class SpaceLayoutData(
    val dock: List<String> = emptyList(),
    val workspace: List<WorkspaceItem> = emptyList(),
    val mainPage: Int = 0,
    val extraPages: Int = 0,
)

/** One Space's layout as kept on the phone, plus the dock widget id (a device-local grant, never exported). */
data class StoredSpaceLayout(
    val layout: SpaceLayoutData,
    val dockWidgetId: Int? = null,
)

/** Both Spaces and which one was showing, as kept on the phone. */
data class StoredSpaces(
    val selected: String,
    val spaces: Map<String, StoredSpaceLayout>,
)

/** What one Space in an import would bring. */
data class SpaceImportSummary(
    val id: String,
    val dockCount: Int,
    val workspaceCount: Int,
    val folderCount: Int,
    val pageCount: Int,
    val skipped: Int,
)

sealed class SpaceImportPreview {
    /** The file can't be used; [reason] says why. Nothing on the phone changes. */
    data class Refused(val reason: String) : SpaceImportPreview()

    data class Ready(
        val schemaVersion: Int,
        val spaces: Map<String, SpaceLayoutData>,
        val summaries: List<SpaceImportSummary>,
        val notes: List<String>,
    ) : SpaceImportPreview()
}

/**
 * VictorSpaces recovery: a versioned export of the Space layouts (Personal and Developer docks,
 * workspaces, folders and pages), a checked preview of an import, and the last working layout kept
 * on the phone for a one-tap roll back.
 *
 * An export holds layouts only. It never holds widget ids (device-local widget grants), hidden or
 * locked apps, privacy PINs, pairing or controller state, tokens or keys.
 */
object SpaceLayoutExport {
    const val FORMAT = "victorlaunch.spaces"
    const val SCHEMA_VERSION = 1
    const val LAST_WORKING_VERSION = 1
    val SPACE_IDS = listOf(VictorSpaces.PERSONAL, "developer")
    const val MAX_DOCK = 64
    const val MAX_TEXT = 2_000_000

    private val json = Json { ignoreUnknownKeys = true }
    private val KINDS = setOf(WorkspaceItem.KIND_APP, WorkspaceItem.KIND_FOLDER, WorkspaceItem.KIND_WIDGET)

    /** Field names a layout export never has. Any of them in a file means it isn't a layout export. */
    private val GRANT_OR_SECRET_KEY =
        Regex("(?i)(widget|grant|permission|pin$|^pin|pairing|paired|controller|externalcontrol|hidden|locked|lock)")

    private fun isWidget(item: WorkspaceItem) = item.kind == WorkspaceItem.KIND_WIDGET || item.widgetId != null

    private fun plural(n: Int, one: String, many: String = one + "s") = if (n == 1) one else many

    fun exportJson(spaces: Map<String, SpaceLayoutData>): String {
        val text =
            buildJsonObject {
                put("format", FORMAT)
                put("schemaVersion", SCHEMA_VERSION)
                put(
                    "spaces",
                    JsonArray(
                        SPACE_IDS.mapNotNull { id ->
                            val s = spaces[id] ?: return@mapNotNull null
                            buildJsonObject {
                                put("id", id)
                                put("dock", JsonArray(s.dock.filter { it.isNotBlank() }.take(MAX_DOCK).map { JsonPrimitive(it) }))
                                put("mainPage", s.mainPage.coerceIn(ConfigBackupCodec.PAGE_RANGE))
                                put("extraPages", s.extraPages.coerceIn(ConfigBackupCodec.PAGE_RANGE))
                                put("workspace", JsonArray(s.workspace.filterNot { isWidget(it) }.map { encodeItem(it) }))
                            }
                        },
                    ),
                )
            }.toString()
        // Same secret check as a launcher backup: forbidden field names and token-shaped values.
        ConfigBackupCodec.scan(text)
        return text
    }

    private fun encodeItem(it: WorkspaceItem): JsonObject =
        buildJsonObject {
            put("packageName", it.packageName)
            put("x", it.x)
            put("y", it.y)
            put("kind", it.kind)
            put("page", it.page)
            if (it.folderId != null) put("folderId", it.folderId)
            if (it.title != null) put("title", it.title)
            if (it.children.isNotEmpty()) put("children", JsonArray(it.children.map { c -> JsonPrimitive(c) }))
            put("spanX", it.spanX)
            put("spanY", it.spanY)
            if (it.placed) put("placed", true)
        }

    private fun primitive(el: JsonElement?): String? = (el as? JsonPrimitive)?.contentOrNull

    /** A JSON string's content; numbers and booleans are not names. */
    private fun stringOrNull(el: JsonElement?): String? = (el as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun intOr(el: JsonElement?, default: Int): Int {
        val raw = primitive(el) ?: return default
        return raw.toIntOrNull() ?: if (raw.toBigIntegerOrNull() != null) Int.MIN_VALUE else default
    }

    private fun grantKeys(root: JsonElement): List<String> {
        val found = mutableListOf<String>()
        fun walk(el: JsonElement) {
            when (el) {
                is JsonObject ->
                    el.forEach { (k, v) ->
                        if (GRANT_OR_SECRET_KEY.containsMatchIn(k)) found.add(k)
                        walk(v)
                    }
                is JsonArray -> el.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(root)
        return found
    }

    /** Reads and checks a layout export without touching the phone. Corrupt or unsupported files are refused. */
    fun preview(text: String): SpaceImportPreview {
        if (text.length > MAX_TEXT) return SpaceImportPreview.Refused("That file is too large to be a Space layout export.")
        val root =
            try {
                ConfigBackupCodec.scan(text)
                json.parseToJsonElement(text)
            } catch (e: ForbiddenBackupContentException) {
                return SpaceImportPreview.Refused("That file holds something that looks like a secret or key, so it was refused.")
            } catch (e: Exception) {
                return SpaceImportPreview.Refused("That file isn't valid JSON, so it was refused.")
            }
        val obj = root as? JsonObject ?: return SpaceImportPreview.Refused("That file isn't a Space layout export.")
        if (primitive(obj["format"]) != FORMAT) {
            return SpaceImportPreview.Refused("That file isn't a Space layout export (use Settings → Backup for launcher backups).")
        }
        val schema = primitive(obj["schemaVersion"])?.toIntOrNull()
            ?: return SpaceImportPreview.Refused("That file has no schema version, so it was refused.")
        if (schema != SCHEMA_VERSION) {
            return SpaceImportPreview.Refused("That file uses layout schema version $schema; this VictorLaunch reads version $SCHEMA_VERSION.")
        }
        val grants = grantKeys(obj)
        if (grants.isNotEmpty()) {
            return SpaceImportPreview.Refused(
                "That file carries settings a layout export never has (${grants.distinct().take(3).joinToString()}), so it was refused.",
            )
        }
        val arr = obj["spaces"] as? JsonArray ?: return SpaceImportPreview.Refused("That file lists no Spaces, so it was refused.")
        val notes = mutableListOf<String>()
        val spaces = LinkedHashMap<String, SpaceLayoutData>()
        val summaries = mutableListOf<SpaceImportSummary>()
        for (el in arr) {
            if (el !is JsonObject) {
                notes.add("Skipped a Space entry that isn't an object")
                continue
            }
            val s = el
            val id = primitive(s["id"])
            if (id == null || id !in SPACE_IDS) {
                notes.add("Skipped unknown Space ${id ?: "?"}")
                continue
            }
            if (id in spaces) {
                notes.add("Skipped a repeated $id Space")
                continue
            }
            var skipped = 0
            val dockRaw = s["dock"] as? JsonArray
            if (s.containsKey("dock") && dockRaw == null) return SpaceImportPreview.Refused("The $id dock is damaged, so the file was refused.")
            val dock = dockRaw.orEmpty().mapNotNull { stringOrNull(it)?.takeIf { p -> p.isNotBlank() } }
            skipped += (dockRaw?.size ?: 0) - dock.size
            val cappedDock = dock.take(MAX_DOCK)
            if (dock.size > MAX_DOCK) skipped += dock.size - MAX_DOCK
            val wsRaw = s["workspace"]
            if (s.containsKey("workspace") && wsRaw !is JsonArray) {
                return SpaceImportPreview.Refused("The $id workspace is damaged, so the file was refused.")
            }
            val items = mutableListOf<WorkspaceItem>()
            var widgets = 0
            for (itemEl in (wsRaw as? JsonArray).orEmpty()) {
                if (itemEl !is JsonObject) {
                    skipped++
                    continue
                }
                val o = itemEl
                val kind = primitive(o["kind"]) ?: WorkspaceItem.KIND_APP
                val pkg = primitive(o["packageName"]) ?: ""
                if (kind == WorkspaceItem.KIND_WIDGET) {
                    widgets++
                    continue
                }
                if (kind !in KINDS || (kind == WorkspaceItem.KIND_APP && pkg.isBlank())) {
                    skipped++
                    continue
                }
                val x = intOr(o["x"], 0)
                val y = intOr(o["y"], 0)
                val page = intOr(o["page"], 0)
                val spanX = intOr(o["spanX"], 1)
                val spanY = intOr(o["spanY"], 1)
                if (x !in ConfigBackupCodec.CELL_RANGE || y !in ConfigBackupCodec.CELL_RANGE ||
                    page !in ConfigBackupCodec.PAGE_RANGE || spanX !in ConfigBackupCodec.SPAN_RANGE ||
                    spanY !in ConfigBackupCodec.SPAN_RANGE
                ) {
                    skipped++
                    continue
                }
                items.add(
                    WorkspaceItem(
                        packageName = pkg,
                        x = x,
                        y = y,
                        kind = kind,
                        page = page,
                        folderId = primitive(o["folderId"])?.ifBlank { null },
                        title = primitive(o["title"])?.ifBlank { null },
                        children = (o["children"] as? JsonArray)?.mapNotNull { primitive(it)?.takeIf { c -> c.isNotBlank() } } ?: emptyList(),
                        spanX = spanX,
                        spanY = spanY,
                        placed = primitive(o["placed"]) == "true",
                    ),
                )
            }
            val kept =
                if (items.size > LayoutPatch.MAX_WORKSPACE) {
                    skipped += items.size - LayoutPatch.MAX_WORKSPACE
                    items.take(LayoutPatch.MAX_WORKSPACE)
                } else {
                    items
                }
            val mainPage = intOr(s["mainPage"], 0).coerceIn(ConfigBackupCodec.PAGE_RANGE)
            val extraPages = intOr(s["extraPages"], 0).coerceIn(ConfigBackupCodec.PAGE_RANGE)
            val pages = maxOf(WorkspacePages.pageCount(kept) + extraPages, mainPage + 1).coerceIn(1, 32)
            if (widgets > 0) notes.add("$id: left out $widgets ${plural(widgets, "widget")} (widgets stay on this phone)")
            if (skipped > 0) notes.add("$id: skipped $skipped damaged, off-grid or extra items")
            spaces[id] = SpaceLayoutData(cappedDock, kept, mainPage, extraPages)
            summaries.add(
                SpaceImportSummary(id, cappedDock.size, kept.size, kept.count { it.kind == WorkspaceItem.KIND_FOLDER }, pages, skipped + widgets),
            )
        }
        if (spaces.isEmpty()) return SpaceImportPreview.Refused("That file has no Personal or Developer layout, so it was refused.")
        return SpaceImportPreview.Ready(schema, spaces, summaries, notes)
    }

    /** Plain lines for the preview dialog. */
    fun previewLines(ready: SpaceImportPreview.Ready): List<String> =
        listOf("Layout schema version ${ready.schemaVersion}") +
            ready.summaries.map { s ->
                val name = if (s.id == VictorSpaces.PERSONAL) "Personal" else "Developer"
                "$name: ${s.pageCount} ${plural(s.pageCount, "page")}, ${s.dockCount} dock ${plural(s.dockCount, "app")}, " +
                    "${s.workspaceCount} home ${plural(s.workspaceCount, "item")} (${s.folderCount} ${plural(s.folderCount, "folder")})" +
                    if (s.skipped > 0) ", ${s.skipped} skipped" else ""
            } + ready.notes +
            listOf("Spaces not in the file stay as they are. Widgets, privacy settings and pairing are not changed.")

    // ---- Last working layout (kept on the phone only) ----

    fun encodeStored(stored: StoredSpaces): String =
        buildJsonObject {
            put("version", LAST_WORKING_VERSION)
            put("selected", stored.selected)
            put(
                "spaces",
                JsonArray(
                    SPACE_IDS.mapNotNull { id ->
                        val s = stored.spaces[id] ?: return@mapNotNull null
                        buildJsonObject {
                            put("id", id)
                            put("dock", JsonArray(s.layout.dock.map { JsonPrimitive(it) }))
                            put("mainPage", s.layout.mainPage)
                            put("extraPages", s.layout.extraPages)
                            if (s.dockWidgetId != null) put("dockWidgetId", s.dockWidgetId)
                            put(
                                "workspace",
                                JsonArray(
                                    s.layout.workspace.map { item ->
                                        val base = encodeItem(item)
                                        if (item.widgetId != null) JsonObject(base + ("widgetId" to JsonPrimitive(item.widgetId))) else base
                                    },
                                ),
                            )
                        }
                    },
                ),
            )
        }.toString()

    /** The saved last working layout, or null if it is missing or damaged (then nothing is restored). */
    fun decodeStored(text: String?): StoredSpaces? {
        if (text.isNullOrBlank()) return null
        return try {
            val obj = json.parseToJsonElement(text) as? JsonObject ?: return null
            if (primitive(obj["version"])?.toIntOrNull() != LAST_WORKING_VERSION) return null
            val arr = obj["spaces"] as? JsonArray ?: return null
            val spaces = LinkedHashMap<String, StoredSpaceLayout>()
            for (el in arr) {
                val s = el as? JsonObject ?: return null
                val id = primitive(s["id"]) ?: return null
                if (id !in SPACE_IDS) continue
                val dock = (s["dock"] as? JsonArray)?.map { primitive(it) ?: return null } ?: emptyList()
                val items =
                    (s["workspace"] as? JsonArray)?.map { itemEl ->
                        val o = itemEl as? JsonObject ?: return null
                        WorkspaceItem(
                            packageName = primitive(o["packageName"]) ?: "",
                            x = intOr(o["x"], 0),
                            y = intOr(o["y"], 0),
                            kind = primitive(o["kind"]) ?: WorkspaceItem.KIND_APP,
                            page = intOr(o["page"], 0),
                            folderId = primitive(o["folderId"]),
                            title = primitive(o["title"]),
                            children = (o["children"] as? JsonArray)?.mapNotNull { primitive(it) } ?: emptyList(),
                            widgetId = primitive(o["widgetId"])?.toIntOrNull(),
                            spanX = intOr(o["spanX"], 1),
                            spanY = intOr(o["spanY"], 1),
                            placed = primitive(o["placed"]) == "true",
                        )
                    } ?: emptyList()
                spaces[id] =
                    StoredSpaceLayout(
                        SpaceLayoutData(dock, items, intOr(s["mainPage"], 0), intOr(s["extraPages"], 0)),
                        primitive(s["dockWidgetId"])?.toIntOrNull(),
                    )
            }
            if (VictorSpaces.PERSONAL !in spaces) return null
            StoredSpaces(primitive(obj["selected"]) ?: VictorSpaces.PERSONAL, spaces)
        } catch (e: Exception) {
            null
        }
    }
}
