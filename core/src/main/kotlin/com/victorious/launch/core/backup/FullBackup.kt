package com.victorious.launch.core.backup

import com.victorious.launch.core.launcher.WidgetStacks
import com.victorious.launch.core.launcher.WidgetStyles
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class FullBackupException(message: String) : Exception(message)

/**
 * A full VictorLaunch backup in one zip file (Settings → Backup → Back up everything to a zip).
 *
 * The zip holds:
 * - `manifest.json`: format name, version, when it was made and by which build.
 * - `launcher.json`: the same file as Export to file ([ConfigBackupCodec]), so the same secret
 *   checks and the same bounds apply on the way in.
 * - `settings.json`: the launcher settings in [SETTINGS], and nothing else.
 * - `widgets.json`: each widget's app (its provider) and the look you gave it.
 *
 * What is never written: the GitHub token, the VirusTotal key, the pairing record, the node id,
 * and every switch that needs its own confirm or permission on the phone (external control,
 * controller full control, Shizuku, root shell, Mods, Network Monitor, notification badges,
 * contacts and calendar search, guest mode, per-app settings, the low battery alert switch).
 * A restore can't turn any of those on, because they aren't in the file and the reader drops
 * any key it doesn't know.
 */
object FullBackup {
    const val FORMAT = "victorlaunch-full-backup"
    const val VERSION = 1
    const val ENTRY_MANIFEST = "manifest.json"
    const val ENTRY_LAUNCHER = "launcher.json"
    const val ENTRY_SETTINGS = "settings.json"
    const val ENTRY_WIDGETS = "widgets.json"
    private val KNOWN_ENTRIES = setOf(ENTRY_MANIFEST, ENTRY_LAUNCHER, ENTRY_SETTINGS, ENTRY_WIDGETS)

    /** A real backup is a few hundred KB at most; past this the file is damaged or not ours. */
    const val MAX_ENTRY_BYTES = 4 * 1024 * 1024
    const val MAX_ENTRIES = 32
    const val MAX_WIDGETS = 200
    const val MAX_STRING = 4000

    private val json =
        Json {
            ignoreUnknownKeys = true
            prettyPrint = true
        }

    enum class Type { BOOL, INT, STRING }

    /** One launcher setting the zip carries. [range] holds an INT to what its own screen allows. */
    data class Setting(val key: String, val label: String, val type: Type, val range: IntRange? = null)

    /**
     * Settings a zip carries, by their key in the launcher's preferences. Only these are read
     * from the phone and only these are written back; anything else in a file is ignored.
     */
    val SETTINGS: List<Setting> =
        listOf(
            Setting("fleet_theme_mode", "Theme", Type.STRING),
            Setting("fleet_icon_style", "Icon style", Type.STRING),
            Setting("fleet_theme_schedule", "Theme schedule", Type.STRING),
            Setting("icon_pack_package", "Icon pack", Type.STRING),
            Setting("drawer_show_hidden", "Show hidden apps in the drawer", Type.BOOL),
            Setting("search_shortcuts_enabled", "Search shortcuts", Type.BOOL),
            Setting("search_rank_by_use", "Rank search by use", Type.BOOL),
            Setting("search_settings_enabled", "Search phone settings", Type.BOOL),
            Setting("search_calculator_enabled", "Search calculator", Type.BOOL),
            Setting("search_web_fallback_enabled", "Web search fallback", Type.BOOL),
            Setting("search_web_engine", "Web search engine", Type.STRING),
            Setting("search_web_custom_template", "Custom web search link", Type.STRING),
            Setting("swipe_folders", "Swipe-to-open folders", Type.STRING),
            Setting("glance_enabled", "At a glance", Type.BOOL),
            Setting("auto_add_new_apps", "Add new apps to home", Type.BOOL),
            Setting("share_target_pins", "Pinned share targets", Type.STRING),
            Setting("default_app_store", "Default app store", Type.STRING),
            Setting("battery_alert_pct", "Low battery alert level", Type.INT, 2..14),
            Setting("droidcommand_features", "DroidCommand AI features", Type.BOOL),
        )
    private val SETTINGS_BY_KEY = SETTINGS.associateBy { it.key }

    data class WidgetRecord(
        val widgetId: Int,
        /** The widget's provider as `package/class`, or null when the phone couldn't say. */
        val provider: String?,
        /** The look, in [WidgetStyles.encode]'s form; empty for the theme's look. */
        val style: String,
    ) {
        val providerPackage: String? get() = provider?.substringBefore('/')
    }

    data class Contents(
        val createdAtMs: Long,
        val appVersion: String,
        /** [ConfigBackupCodec.exportJson]'s text. */
        val launcherJson: String,
        val settings: Map<String, JsonPrimitive>,
        val widgets: List<WidgetRecord>,
        /** What a damaged or hand-edited file held that was left out. */
        val notes: List<String> = emptyList(),
    )

    /**
     * Keeps from [raw] (the launcher's preferences, key to value) only the [SETTINGS] with the
     * right type, in range, and with no secret in them.
     */
    fun settingsFrom(raw: Map<String, Any?>): Map<String, JsonPrimitive> =
        SETTINGS.mapNotNull { s ->
            val v = raw[s.key] ?: return@mapNotNull null
            val p =
                when (s.type) {
                    Type.BOOL -> (v as? Boolean)?.let { JsonPrimitive(it) }
                    Type.INT -> (v as? Int)?.takeIf { s.range == null || it in s.range }?.let { JsonPrimitive(it) }
                    Type.STRING -> (v as? String)?.takeIf { stringOk(it) }?.let { JsonPrimitive(it) }
                }
            p?.let { s.key to it }
        }.toMap()

    private fun stringOk(value: String): Boolean =
        value.length <= MAX_STRING && !ConfigBackupCodec.namesSecret(value) && !looksLikeToken(value)

    private val TOKEN_SHAPE =
        Regex("""(gh[pousr]_[A-Za-z0-9]{6,}|github_pat_[A-Za-z0-9_]{6,})|-----BEGIN [A-Z ]*PRIVATE KEY-----""")

    private fun looksLikeToken(value: String) = TOKEN_SHAPE.containsMatchIn(value)

    private val PROVIDER = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+/[A-Za-z0-9_.$]{1,255}$")

    /** Writes [contents] as a zip to [out]. Throws [ForbiddenBackupContentException] if a part holds a secret. */
    fun write(contents: Contents, out: OutputStream) {
        ConfigBackupCodec.scan(contents.launcherJson)
        val settingsText = json.encodeToString(JsonObject.serializer(), encodeSettings(contents.settings))
        val widgetsText = json.encodeToString(JsonObject.serializer(), encodeWidgets(contents.widgets))
        ConfigBackupCodec.scan(settingsText)
        ConfigBackupCodec.scan(widgetsText)
        val manifest =
            buildJsonObject {
                put("format", FORMAT)
                put("version", VERSION)
                put("createdAtMs", contents.createdAtMs)
                put("appVersion", contents.appVersion)
                put("entries", buildJsonArray { listOf(ENTRY_LAUNCHER, ENTRY_SETTINGS, ENTRY_WIDGETS).forEach { add(JsonPrimitive(it)) } })
            }
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name).apply { time = contents.createdAtMs })
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            entry(ENTRY_MANIFEST, json.encodeToString(JsonObject.serializer(), manifest))
            entry(ENTRY_LAUNCHER, contents.launcherJson)
            entry(ENTRY_SETTINGS, settingsText)
            entry(ENTRY_WIDGETS, widgetsText)
        }
    }

    fun toBytes(contents: Contents): ByteArray = ByteArrayOutputStream().also { write(contents, it) }.toByteArray()

    /**
     * Reads a zip made by [write]. Entries are read by name into memory with a size cap, so a
     * path inside the zip is never used as a file path. Throws [FullBackupException] when the
     * file isn't a VictorLaunch backup, and [ForbiddenBackupContentException] when it holds a
     * secret. Unknown entries and unknown settings are left out and noted.
     */
    fun read(input: InputStream): Contents {
        val parts = mutableMapOf<String, String>()
        val notes = mutableListOf<String>()
        var count = 0
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    count++
                    if (count > MAX_ENTRIES) throw FullBackupException("This zip has too many files to be a VictorLaunch backup")
                    if (e.isDirectory) continue
                    val name = e.name
                    if (name !in KNOWN_ENTRIES) {
                        notes += "Skipped a file VictorLaunch doesn't know: ${name.take(60)}"
                        continue
                    }
                    if (name in parts) throw FullBackupException("This zip holds $name twice")
                    parts[name] = readCapped(zip, name)
                }
            }
        } catch (e: FullBackupException) {
            throw e
        } catch (e: java.util.zip.ZipException) {
            throw FullBackupException("This isn't a zip file VictorLaunch can read")
        }
        val manifestText = parts[ENTRY_MANIFEST] ?: throw FullBackupException("This zip isn't a VictorLaunch backup (no manifest.json)")
        ConfigBackupCodec.scan(manifestText)
        val manifest =
            runCatching { json.parseToJsonElement(manifestText) as? JsonObject }.getOrNull()
                ?: throw FullBackupException("This backup's manifest can't be read")
        if ((manifest["format"] as? JsonPrimitive)?.contentOrNull != FORMAT) {
            throw FullBackupException("This zip isn't a VictorLaunch backup")
        }
        val version = (manifest["version"] as? JsonPrimitive)?.intOrNull ?: 0
        if (version < 1 || version > VERSION) {
            throw FullBackupException("This backup was made by a newer VictorLaunch (format $version). Update VictorLaunch first.")
        }
        val launcher = parts[ENTRY_LAUNCHER] ?: throw FullBackupException("This backup has no launcher.json")
        ConfigBackupCodec.scan(launcher)
        val settings =
            parts[ENTRY_SETTINGS]?.let {
                ConfigBackupCodec.scan(it)
                decodeSettings(it, notes)
            }.orEmpty()
        val widgets =
            parts[ENTRY_WIDGETS]?.let {
                ConfigBackupCodec.scan(it)
                decodeWidgets(it, notes)
            }.orEmpty()
        return Contents(
            createdAtMs = (manifest["createdAtMs"] as? JsonPrimitive)?.longOrNull ?: 0L,
            appVersion = (manifest["appVersion"] as? JsonPrimitive)?.contentOrNull.orEmpty().take(40),
            launcherJson = launcher,
            settings = settings,
            widgets = widgets,
            notes = notes,
        )
    }

    private fun readCapped(zip: ZipInputStream, name: String): String {
        val buf = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = zip.read(chunk)
            if (n < 0) break
            total += n
            if (total > MAX_ENTRY_BYTES) throw FullBackupException("$name in this zip is too large to be a VictorLaunch backup")
            buf.write(chunk, 0, n)
        }
        return buf.toString(Charsets.UTF_8.name())
    }

    private fun encodeSettings(settings: Map<String, JsonPrimitive>): JsonObject =
        buildJsonObject {
            put("schemaVersion", 1)
            put(
                "settings",
                JsonObject(settingsFrom(rawValues(settings))),
            )
        }

    /** [settings] as plain values (Boolean, Int or String), the form [settingsFrom] takes. */
    fun rawValues(settings: Map<String, JsonPrimitive>): Map<String, Any?> = settings.mapValues { (_, p) -> primitiveValue(p) }

    private fun primitiveValue(p: JsonPrimitive): Any? =
        when {
            p.isString -> p.content
            p.booleanOrNull != null -> p.booleanOrNull
            p.intOrNull != null -> p.intOrNull
            else -> null
        }

    private fun decodeSettings(text: String, notes: MutableList<String>): Map<String, JsonPrimitive> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: run {
            notes += "settings.json couldn't be read, so your settings stay as they are"
            return emptyMap()
        }
        val obj = root["settings"] as? JsonObject ?: return emptyMap()
        val raw = mutableMapOf<String, Any?>()
        obj.forEach { (key, el) ->
            val spec = SETTINGS_BY_KEY[key]
            val p = el as? JsonPrimitive
            if (spec == null) {
                notes += "Skipped a setting VictorLaunch doesn't restore: ${key.take(40)}"
                return@forEach
            }
            val v =
                when (spec.type) {
                    Type.BOOL -> p?.takeIf { !it.isString }?.booleanOrNull
                    Type.INT -> p?.takeIf { !it.isString }?.intOrNull
                    Type.STRING -> p?.takeIf { it.isString }?.content
                }
            if (v == null) notes += "Skipped ${spec.label}: the value isn't the right kind" else raw[key] = v
        }
        val kept = settingsFrom(raw)
        (raw.keys - kept.keys).forEach { k -> notes += "Skipped ${SETTINGS_BY_KEY[k]?.label ?: k}: the value is out of range or holds a key" }
        return kept
    }

    private fun encodeWidgets(widgets: List<WidgetRecord>): JsonObject =
        buildJsonObject {
            put("schemaVersion", 1)
            put(
                "widgets",
                JsonArray(
                    widgets.take(MAX_WIDGETS).map { w ->
                        buildJsonObject {
                            put("widgetId", w.widgetId)
                            w.provider?.takeIf { PROVIDER.matches(it) }?.let { put("provider", it) }
                            val style = WidgetStyles.encode(WidgetStyles.decode(w.style))
                            if (style.isNotEmpty()) put("style", style)
                        }
                    },
                ),
            )
        }

    private fun decodeWidgets(text: String, notes: MutableList<String>): List<WidgetRecord> {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: run {
            notes += "widgets.json couldn't be read, so widget looks aren't restored"
            return emptyList()
        }
        val arr = root["widgets"] as? JsonArray ?: return emptyList()
        if (arr.size > MAX_WIDGETS) notes += "Kept the first $MAX_WIDGETS widgets of ${arr.size}"
        return arr.take(MAX_WIDGETS).mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = (o["widgetId"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val provider = (o["provider"] as? JsonPrimitive)?.contentOrNull?.takeIf { PROVIDER.matches(it) }
            val style = (o["style"] as? JsonPrimitive)?.contentOrNull?.take(MAX_STRING).orEmpty()
            WidgetRecord(id, provider, WidgetStyles.encode(WidgetStyles.decode(style)))
        }.distinctBy { it.widgetId }
    }

    /** What a restore does with the backup's widgets on this phone. */
    data class WidgetPlan(
        /** Widget id to the look to give it: ids this phone still holds for the same app. */
        val restyle: Map<Int, String>,
        /** Widgets in the restored layout this phone can't show (another phone, or a reinstall). */
        val missing: List<WidgetRecord>,
    )

    /**
     * Matches the backup's widgets to [hostProviders] (each id this phone's widget host holds, to
     * its provider as `package/class`, null if unknown). A widget comes back with its look only
     * when the same id is still bound to the same app; Android gives a fresh id to every widget
     * added on another phone or after a reinstall, and only you can bind a new one.
     * [layoutIds] are the widget ids the restored layout uses.
     */
    fun planWidgets(
        records: List<WidgetRecord>,
        layoutIds: Collection<Int>,
        hostProviders: Map<Int, String?>,
    ): WidgetPlan {
        val byId = records.associateBy { it.widgetId }
        val restyle = mutableMapOf<Int, String>()
        val missing = mutableListOf<WidgetRecord>()
        layoutIds.distinct().forEach { id ->
            val rec = byId[id]
            val bound = hostProviders.containsKey(id)
            val same = bound && (rec?.provider == null || hostProviders[id] == null || hostProviders[id] == rec.provider)
            if (same) {
                if (rec != null) restyle[id] = rec.style
            } else {
                missing += rec ?: WidgetRecord(id, null, "")
            }
        }
        return WidgetPlan(restyle, missing)
    }

    /** Every widget id used by [workspace], stacks included. */
    fun layoutWidgetIds(workspace: List<WorkspaceItem>): List<Int> = workspace.flatMap { WidgetStacks.ids(it) }

    /**
     * Takes [ids] out of [prefs]' layout, so home doesn't show empty boxes for widgets this phone
     * can't show. A stack keeps its other widgets; a slot with none left goes.
     */
    fun dropWidgets(prefs: LauncherPreferences, ids: Collection<Int>): LauncherPreferences {
        if (ids.isEmpty()) return prefs
        val gone = ids.toSet()
        val workspace =
            prefs.workspace.mapNotNull { item ->
                if (item.kind != WorkspaceItem.KIND_WIDGET) return@mapNotNull item
                val all = WidgetStacks.ids(item)
                if (all.none { it in gone }) return@mapNotNull item
                val left = all.filterNot { it in gone }
                if (left.isEmpty()) null else item.copy(widgetId = left.first(), children = left.drop(1).map { it.toString() })
            }
        return prefs.copy(workspace = workspace)
    }

    /** One line per setting the restore would change, for the preview. */
    fun settingsChanges(live: Map<String, JsonPrimitive>, incoming: Map<String, JsonPrimitive>): List<String> =
        SETTINGS.mapNotNull { s ->
            val next = incoming[s.key] ?: return@mapNotNull null
            val now = live[s.key]
            if (now == next) null else "${s.label}: ${show(s, now)} → ${show(s, next)}"
        }

    private fun show(s: Setting, p: JsonPrimitive?): String =
        when {
            p == null -> "default"
            s.type == Type.BOOL -> if (p.booleanOrNull == true) "on" else "off"
            s.type == Type.STRING && p.content.length > 30 -> "(changed)"
            s.type == Type.STRING && p.content.isEmpty() -> "none"
            else -> p.content
        }

    /** A name for a new backup file. */
    fun fileName(nowMs: Long): String {
        val f = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
        return "victorlaunch-backup-${f.format(java.util.Date(nowMs))}.zip"
    }
}
