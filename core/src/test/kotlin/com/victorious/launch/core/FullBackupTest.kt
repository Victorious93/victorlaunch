package com.victorious.launch.core

import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ForbiddenBackupContentException
import com.victorious.launch.core.backup.FullBackup
import com.victorious.launch.core.backup.FullBackupException
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.backup.WorkspaceItem
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FullBackupTest {
    private val prefs =
        LauncherPreferences(
            dock = listOf("com.android.chrome"),
            workspace =
                listOf(
                    WorkspaceItem("com.android.chrome", 0, 0),
                    WorkspaceItem("", 1, 0, kind = WorkspaceItem.KIND_WIDGET, widgetId = 7, spanX = 2, spanY = 2),
                    WorkspaceItem("", 0, 2, kind = WorkspaceItem.KIND_WIDGET, widgetId = 8, children = listOf("9"), spanX = 4),
                ),
        )

    private fun contents(
        settings: Map<String, JsonPrimitive> = mapOf("fleet_theme_mode" to JsonPrimitive("NEON_RING"), "glance_enabled" to JsonPrimitive(false)),
        widgets: List<FullBackup.WidgetRecord> =
            listOf(
                FullBackup.WidgetRecord(7, "com.victorious.launch/.widgets.DeviceWidget", "bold=1;scale=120"),
                FullBackup.WidgetRecord(8, "com.example.weather/com.example.weather.Big", "card=FF1C1F2A;alpha=60"),
            ),
    ) = FullBackup.Contents(
        createdAtMs = 1_766_000_000_000,
        appVersion = "1.0-test",
        launcherJson = ConfigBackupCodec.exportJson(prefs),
        settings = settings,
        widgets = widgets,
    )

    private fun roundTrip(c: FullBackup.Contents) = FullBackup.read(ByteArrayInputStream(FullBackup.toBytes(c)))

    @Test
    fun zipRoundTripsEveryPart() {
        val back = roundTrip(contents())
        assertEquals(1_766_000_000_000, back.createdAtMs)
        assertEquals("1.0-test", back.appVersion)
        assertEquals(prefs.workspace, ConfigBackupCodec.decode(back.launcherJson).workspace)
        assertEquals(JsonPrimitive("NEON_RING"), back.settings["fleet_theme_mode"])
        assertEquals(JsonPrimitive(false), back.settings["glance_enabled"])
        assertEquals("bold=1;scale=120", back.widgets.first { it.widgetId == 7 }.style)
        assertEquals("com.example.weather", back.widgets.first { it.widgetId == 8 }.providerPackage)
        assertTrue(back.notes.isEmpty())
    }

    @Test
    fun onlyAllowlistedSettingsAreReadFromThePhone() {
        val raw =
            mapOf(
                "fleet_theme_mode" to "AMOLED",
                "external_control_enabled" to true,
                "controller_full_control" to true,
                "mods_master_enabled" to true,
                "network_monitor_enabled" to true,
                "node_id" to "vl-abc",
                "battery_alert_enabled" to true,
                "battery_alert_pct" to 9,
                "glance_enabled" to "yes",
            )
        val kept = FullBackup.settingsFrom(raw)
        assertEquals(setOf("fleet_theme_mode", "battery_alert_pct"), kept.keys)
    }

    @Test
    fun settingsOutOfRangeOrHoldingAKeyAreLeftOut() {
        val kept =
            FullBackup.settingsFrom(
                mapOf(
                    "battery_alert_pct" to 40,
                    "search_web_custom_template" to "https://search.example/?q=%s&api_key=abc",
                    "default_app_store" to "ghp_abcdefghijklmnop",
                ),
            )
        assertTrue(kept.isEmpty())
    }

    @Test
    fun aHandMadeZipCannotTurnOnGatedSwitches() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
            put("manifest.json", """{"format":"victorlaunch-full-backup","version":1}""")
            put("launcher.json", ConfigBackupCodec.exportJson(prefs))
            put(
                "settings.json",
                """{"settings":{"external_control_enabled":true,"controller_full_control":true,"glance_enabled":false,"battery_alert_pct":99}}""",
            )
            put("../../evil.sh", "echo hi")
        }
        val back = FullBackup.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(setOf("glance_enabled"), back.settings.keys)
        assertTrue(back.notes.any { it.contains("external_control_enabled") })
        assertTrue(back.notes.any { it.contains("evil.sh") })
        assertTrue(back.notes.any { it.contains("Low battery alert level") })
    }

    @Test(expected = ForbiddenBackupContentException::class)
    fun aTokenInsideTheZipRefusesTheFile() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write("""{"format":"victorlaunch-full-backup","version":1}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("launcher.json"))
            zip.write("""{"githubToken":"x"}""".toByteArray())
            zip.closeEntry()
        }
        FullBackup.read(ByteArrayInputStream(out.toByteArray()))
    }

    @Test(expected = FullBackupException::class)
    fun aZipThatIsNotOursIsRefused() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("photo.jpg"))
            zip.write(ByteArray(10))
            zip.closeEntry()
        }
        FullBackup.read(ByteArrayInputStream(out.toByteArray()))
    }

    @Test(expected = FullBackupException::class)
    fun plainTextIsRefused() {
        FullBackup.read(ByteArrayInputStream("not a zip".toByteArray()))
    }

    @Test(expected = FullBackupException::class)
    fun aNewerFormatIsRefused() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write("""{"format":"victorlaunch-full-backup","version":99}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("launcher.json"))
            zip.write(ConfigBackupCodec.exportJson(prefs).toByteArray())
            zip.closeEntry()
        }
        FullBackup.read(ByteArrayInputStream(out.toByteArray()))
    }

    @Test(expected = FullBackupException::class)
    fun anOversizedEntryIsRefused() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("launcher.json"))
            zip.write(ByteArray(FullBackup.MAX_ENTRY_BYTES + 1) { ' '.code.toByte() })
            zip.closeEntry()
        }
        FullBackup.read(ByteArrayInputStream(out.toByteArray()))
    }

    @Test
    fun widgetsComeBackStyledOnlyWhenTheSameIdIsBoundToTheSameApp() {
        val records =
            listOf(
                FullBackup.WidgetRecord(7, "com.victorious.launch/.widgets.DeviceWidget", "bold=1"),
                FullBackup.WidgetRecord(8, "com.example.weather/com.example.weather.Big", "alpha=60"),
                FullBackup.WidgetRecord(9, "com.example.clock/com.example.clock.W", ""),
            )
        val plan =
            FullBackup.planWidgets(
                records,
                FullBackup.layoutWidgetIds(prefs.workspace),
                mapOf(
                    7 to "com.victorious.launch/.widgets.DeviceWidget",
                    8 to "com.other.app/com.other.app.W",
                ),
            )
        assertEquals(mapOf(7 to "bold=1"), plan.restyle)
        assertEquals(listOf(8, 9), plan.missing.map { it.widgetId })
    }

    @Test
    fun droppingMissingWidgetsKeepsTheRestOfAStack() {
        val out = FullBackup.dropWidgets(prefs, listOf(8))
        val stack = out.workspace.first { it.x == 0 && it.y == 2 }
        assertEquals(9, stack.widgetId)
        assertTrue(stack.children.isEmpty())
        val none = FullBackup.dropWidgets(prefs, listOf(7, 8, 9))
        assertFalse(none.workspace.any { it.kind == WorkspaceItem.KIND_WIDGET })
        assertEquals(1, none.workspace.size)
    }

    @Test
    fun previewListsOnlySettingsThatChange() {
        val lines =
            FullBackup.settingsChanges(
                live = mapOf("glance_enabled" to JsonPrimitive(true), "fleet_theme_mode" to JsonPrimitive("NEON_RING")),
                incoming = mapOf("glance_enabled" to JsonPrimitive(false), "fleet_theme_mode" to JsonPrimitive("NEON_RING")),
            )
        assertEquals(listOf("At a glance: on → off"), lines)
    }

    @Test
    fun fileNameIsAZip() {
        assertTrue(FullBackup.fileName(1_766_000_000_000).matches(Regex("victorlaunch-backup-\\d{8}-\\d{4}\\.zip")))
    }
}
