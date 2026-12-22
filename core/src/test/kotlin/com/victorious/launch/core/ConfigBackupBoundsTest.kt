package com.victorious.launch.core

import com.victorious.launch.core.backup.BackupConflictPolicy
import com.victorious.launch.core.backup.ConfigBackupCodec
import com.victorious.launch.core.backup.ForbiddenBackupContentException
import com.victorious.launch.core.backup.LauncherPreferences
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WorkspacePages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A damaged or hand-edited backup file must not reach the home screen as-is. */
class ConfigBackupBoundsTest {
    private fun wrap(fields: String) = """{"schemaVersion":1,$fields}"""

    @Test
    fun itemOnAHugePageIsDroppedSoThePagerCountStaysSmall() {
        val text =
            wrap(
                """"workspace":[
                  {"packageName":"com.a.b","x":0,"y":0,"page":2147483646},
                  {"packageName":"com.c.d","x":1,"y":0,"page":1}
                ]""",
            )
        val (prefs, notes) = ConfigBackupCodec.decodeWithNotes(text)
        assertEquals(listOf("com.c.d"), prefs.workspace.map { it.packageName })
        assertEquals(2, WorkspacePages.pageCount(prefs.workspace))
        assertTrue(notes.any { it.contains("skipped 1 items placed outside") })
    }

    @Test
    fun numberTooBigForIntIsOutOfRangeNotZero() {
        val text = wrap(""""workspace":[{"packageName":"com.a.b","x":0,"y":0,"page":99999999999}]""")
        assertTrue(ConfigBackupCodec.decode(text).workspace.isEmpty())
    }

    @Test
    fun negativeCellsAndSpansAreDropped() {
        val text =
            wrap(
                """"workspace":[
                  {"packageName":"com.a.b","x":-1,"y":0},
                  {"packageName":"com.a.c","x":0,"y":12},
                  {"packageName":"","kind":"widget","widgetId":7,"x":0,"y":0,"spanX":0},
                  {"packageName":"","kind":"widget","widgetId":8,"x":0,"y":0,"spanY":40},
                  {"packageName":"","kind":"widget","widgetId":9,"x":2,"y":3,"spanX":2,"spanY":2}
                ]""",
            )
        val prefs = ConfigBackupCodec.decode(text)
        assertEquals(listOf(9), prefs.workspace.map { it.widgetId })
    }

    @Test
    fun lastLegalPageAndCellAreKept() {
        val page = ConfigBackupCodec.PAGE_RANGE.last
        val cell = ConfigBackupCodec.CELL_RANGE.last
        val text = wrap(""""workspace":[{"packageName":"com.a.b","x":$cell,"y":$cell,"page":$page}]""")
        val item = ConfigBackupCodec.decode(text).workspace.single()
        assertEquals(page, item.page)
        assertEquals(cell, item.x)
    }

    @Test
    fun damagedEntriesAreSkippedInsteadOfFailingTheWholeImport() {
        val text =
            wrap(
                """"dock":["com.a.b",{"x":1},[1],null,"","com.c.d"],
                "hiddenPackages":[{"p":"q"},"com.h.i"],
                "workspace":[7,"text",{"packageName":"com.a.b","kind":"teleporter"},{"packageName":{"o":1}},{"packageName":"com.ok.app","x":"1","y":0}],
                "islandTabLocked":{"no":true},
                "gridColumns":[5]""",
            )
        val (prefs, notes) = ConfigBackupCodec.decodeWithNotes(text)
        assertEquals(listOf("com.a.b", "com.c.d"), prefs.dock)
        assertEquals(listOf("com.h.i"), prefs.hiddenPackages)
        assertEquals(listOf("com.ok.app"), prefs.workspace.map { it.packageName })
        assertEquals(1, prefs.workspace.single().x)
        assertEquals(false, prefs.islandTabLocked)
        assertEquals(4, prefs.gridColumns)
        assertTrue(notes.any { it.startsWith("dock: skipped 4") })
        assertTrue(notes.any { it.startsWith("workspace: skipped 4 damaged") })
    }

    @Test
    fun gridColumnsOutsideTheSettingsRangeIsClampedWithANote() {
        val (low, lowNotes) = ConfigBackupCodec.decodeWithNotes(wrap(""""gridColumns":0"""))
        assertEquals(3, low.gridColumns)
        assertTrue(lowNotes.any { it.contains("gridColumns 0") })
        assertEquals(6, ConfigBackupCodec.decode(wrap(""""gridColumns":400""")).gridColumns)
        assertEquals(5, ConfigBackupCodec.decode(wrap(""""gridColumns":5""")).gridColumns)
    }

    @Test
    fun dockIsCappedAtTheBridgeLimitAndDeduplicated() {
        val names = (1..15).joinToString(",") { "\"com.app.n$it\"" }
        val (prefs, notes) = ConfigBackupCodec.decodeWithNotes(wrap(""""dock":["com.app.n1",$names]"""))
        assertEquals(10, prefs.dock.size)
        assertEquals("com.app.n1", prefs.dock.first())
        assertEquals(prefs.dock.distinct(), prefs.dock)
        assertTrue(notes.any { it.contains("dock: kept the first 10 of 15") })
    }

    @Test
    fun importReportCarriesTheSkipNotes() {
        val text = wrap(""""workspace":[{"packageName":"com.a.b","x":0,"y":0,"page":-3}]""")
        val report =
            ConfigBackupCodec.import(
                live = LauncherPreferences(),
                incomingJson = text,
                dryRun = true,
                policy = BackupConflictPolicy.OVERWRITE,
                confirmed = false,
            )
        assertTrue(report.preferences!!.workspace.isEmpty())
        assertTrue(report.notes.any { it.contains("outside pages") })
    }

    @Test
    fun validBackupRoundTripsWithNoNotes() {
        val prefs =
            LauncherPreferences(
                dock = listOf("com.android.settings"),
                workspace =
                    listOf(
                        WorkspaceItem("com.a.b", 1, 2, page = 3),
                        WorkspaceItem("", 0, 0, kind = WorkspaceItem.KIND_FOLDER, folderId = "f1", title = "Tools", children = listOf("com.x.y")),
                        WorkspaceItem("", 2, 2, kind = WorkspaceItem.KIND_WIDGET, widgetId = 12, spanX = 2, spanY = 2),
                    ),
                gridColumns = 5,
            )
        val (back, notes) = ConfigBackupCodec.decodeWithNotes(ConfigBackupCodec.exportJson(prefs))
        assertEquals(prefs.workspace, back.workspace)
        assertEquals(prefs.dock, back.dock)
        assertEquals(5, back.gridColumns)
        assertTrue(notes.isEmpty())
    }

    @Test(expected = ForbiddenBackupContentException::class)
    fun topLevelArrayIsRejected() {
        ConfigBackupCodec.decode("""[{"schemaVersion":1}]""")
    }
}
