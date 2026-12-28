package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.WorkspaceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceLayoutExportTest {
    private val folder =
        WorkspaceItem("", 1, 0, kind = WorkspaceItem.KIND_FOLDER, folderId = "f1", title = "Tools", children = listOf("com.a.term", "com.a.files"))
    private val widget = WorkspaceItem("", 2, 2, kind = WorkspaceItem.KIND_WIDGET, widgetId = 77, spanX = 2, spanY = 1)
    private val personal =
        SpaceLayoutData(
            dock = listOf("com.a.phone", "com.a.sms"),
            workspace = listOf(WorkspaceItem("com.a.mail", 0, 0), folder, widget, WorkspaceItem("com.a.maps", 0, 1, page = 2)),
            mainPage = 0,
            extraPages = 1,
        )
    private val developer =
        SpaceLayoutData(dock = listOf("com.a.term"), workspace = listOf(WorkspaceItem("com.a.term", 3, 3, page = 1)), mainPage = 1, extraPages = 0)

    private fun ready(text: String) = SpaceLayoutExport.preview(text) as SpaceImportPreview.Ready
    private fun refused(text: String) = SpaceLayoutExport.preview(text) as SpaceImportPreview.Refused

    @Test fun exportIsVersionedAndRoundTrips() {
        val json = SpaceLayoutExport.exportJson(mapOf("personal" to personal, "developer" to developer))
        assertTrue(json.contains("\"format\":\"victorlaunch.spaces\""))
        assertTrue(json.contains("\"schemaVersion\":1"))
        val p = ready(json)
        assertEquals(1, p.schemaVersion)
        assertEquals(listOf("personal", "developer"), p.spaces.keys.toList())
        assertEquals(personal.copy(workspace = personal.workspace - widget), p.spaces["personal"])
        assertEquals(developer, p.spaces["developer"])
        assertEquals(folder, p.spaces["personal"]!!.workspace[1])
    }

    @Test fun exportLeavesOutWidgetsAndGrants() {
        val json = SpaceLayoutExport.exportJson(mapOf("personal" to personal, "developer" to developer))
        assertFalse(json.contains("widgetId"))
        assertFalse(json.contains("\"widget\""))
        assertFalse(json.contains("77"))
        listOf("dockWidget", "hidden", "locked", "pin", "paired", "controller", "externalControl", "token", "secret").forEach {
            assertFalse(it, json.contains(it, ignoreCase = true))
        }
    }

    @Test fun exportWithTokenShapedValueIsRefused() {
        val leaky = personal.copy(workspace = listOf(folder.copy(title = "ghp_abcdefghijklmnop")))
        var thrown = false
        try {
            SpaceLayoutExport.exportJson(mapOf("personal" to leaky))
        } catch (e: Exception) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test fun previewSummarisesSpacesPagesAndCounts() {
        val p = ready(SpaceLayoutExport.exportJson(mapOf("personal" to personal, "developer" to developer)))
        val personalSummary = p.summaries.first { it.id == "personal" }
        assertEquals(2, personalSummary.dockCount)
        assertEquals(3, personalSummary.workspaceCount)
        assertEquals(1, personalSummary.folderCount)
        // Pages 0..2 used, plus one kept extra page.
        assertEquals(4, personalSummary.pageCount)
        val dev = p.summaries.first { it.id == "developer" }
        assertEquals(2, dev.pageCount)
        val lines = SpaceLayoutExport.previewLines(p)
        assertEquals("Layout schema version 1", lines.first())
        assertTrue(lines.any { it.startsWith("Personal: 4 pages, 2 dock apps, 3 home items (1 folder)") })
        assertTrue(lines.any { it.startsWith("Developer: 2 pages") })
    }

    @Test fun offGridAndDamagedItemsAreSkippedAndCounted() {
        val text =
            """{"format":"victorlaunch.spaces","schemaVersion":1,"spaces":[
               {"id":"personal","dock":["com.a.phone", 5, ""],"workspace":[
                 {"packageName":"com.a.ok","x":0,"y":0},
                 {"packageName":"com.a.far","x":40,"y":0},
                 {"packageName":"com.a.page","x":0,"y":0,"page":99},
                 {"packageName":"","x":1,"y":1},
                 "junk",
                 {"packageName":"","x":2,"y":2,"kind":"widget"}]},
               {"id":"gaming","dock":[]}]}"""
        val p = ready(text)
        assertEquals(listOf("com.a.ok"), p.spaces["personal"]!!.workspace.map { it.packageName })
        assertEquals(listOf("com.a.phone"), p.spaces["personal"]!!.dock)
        val s = p.summaries.single()
        assertEquals(7, s.skipped)
        assertTrue(p.notes.any { it.contains("skipped 6") })
        assertTrue(p.notes.any { it.contains("left out 1 widget") })
        assertTrue(p.notes.any { it.contains("unknown Space gaming") })
    }

    @Test fun corruptJsonIsRefused() {
        assertTrue(refused("{not json").reason.contains("valid JSON"))
        assertTrue(refused("[1,2]").reason.contains("isn't a Space layout export"))
        assertTrue(refused("").reason.isNotEmpty())
        assertTrue(
            refused("""{"format":"victorlaunch.spaces","schemaVersion":1,"spaces":[{"id":"personal","workspace":"oops"}]}""")
                .reason.contains("workspace is damaged"),
        )
    }

    @Test fun unsupportedSchemaOrFormatIsRefused() {
        assertTrue(refused("""{"format":"victorlaunch.spaces","schemaVersion":2,"spaces":[]}""").reason.contains("schema version 2"))
        assertTrue(refused("""{"format":"victorlaunch.spaces","spaces":[]}""").reason.contains("no schema version"))
        // A launcher backup is not a Space layout export.
        assertTrue(refused("""{"schemaVersion":1,"dock":[],"workspace":[]}""").reason.contains("isn't a Space layout export"))
        assertTrue(refused("""{"format":"victorlaunch.spaces","schemaVersion":1,"spaces":[{"id":"gaming"}]}""").reason.contains("no Personal or Developer"))
    }

    @Test fun filesCarryingSecretsOrGrantsAreRefused() {
        assertTrue(
            refused("""{"format":"victorlaunch.spaces","schemaVersion":1,"apiToken":"x","spaces":[{"id":"personal"}]}""")
                .reason.contains("secret"),
        )
        assertTrue(
            refused("""{"format":"victorlaunch.spaces","schemaVersion":1,"spaces":[{"id":"personal","dockWidgetId":4}]}""")
                .reason.contains("never has"),
        )
        assertTrue(
            refused("""{"format":"victorlaunch.spaces","schemaVersion":1,"spaces":[{"id":"personal","workspace":[{"kind":"widget","widgetId":9,"x":0,"y":0}]}]}""")
                .reason.contains("never has"),
        )
        assertTrue(
            refused("""{"format":"victorlaunch.spaces","schemaVersion":1,"pairedControllerPackage":"ai.droidcommand.app","spaces":[{"id":"personal"}]}""")
                .reason.contains("never has"),
        )
    }

    @Test fun lastWorkingSnapshotRoundTripsWithWidgets() {
        val stored =
            StoredSpaces(
                "developer",
                mapOf(
                    "personal" to StoredSpaceLayout(personal, 42),
                    "developer" to StoredSpaceLayout(developer, null),
                ),
            )
        val back = SpaceLayoutExport.decodeStored(SpaceLayoutExport.encodeStored(stored))
        assertEquals(stored, back)
        assertEquals(77, back!!.spaces["personal"]!!.layout.workspace.first { it.kind == WorkspaceItem.KIND_WIDGET }.widgetId)
    }

    @Test fun damagedLastWorkingSnapshotIsNotRestored() {
        assertNull(SpaceLayoutExport.decodeStored(null))
        assertNull(SpaceLayoutExport.decodeStored("["))
        assertNull(SpaceLayoutExport.decodeStored("""{"version":9,"spaces":[{"id":"personal"}]}"""))
        assertNull(SpaceLayoutExport.decodeStored("""{"version":1,"spaces":[{"id":"developer"}]}"""))
    }
}

class SafeStartupTest {
    private val core = SafeStartup

    @Test fun repeatedFailuresTurnSafeModeOnAtThreshold() {
        var s = core.onHomeStart(SafeStartup.State(), 1_000)
        assertTrue(s.pending)
        assertEquals(0, s.failures)
        // Each next start finds the previous one unfinished.
        s = core.onHomeStart(s, 2_000)
        assertEquals(1, s.failures)
        assertFalse(s.safeMode)
        s = core.onHomeStart(s, 3_000)
        assertEquals(2, s.failures)
        assertFalse(s.safeMode)
        s = core.onHomeStart(s, 4_000)
        assertEquals(3, s.failures)
        assertTrue(s.safeMode)
        assertEquals(3, SafeStartup.THRESHOLD)
    }

    @Test fun cleanDrawResetsCountButKeepsSafeMode() {
        var s = SafeStartup.State(pending = true, failures = 3, lastFailureAtMs = 5, safeMode = true)
        s = core.onHomeDrawn(s)
        assertFalse(s.pending)
        assertEquals(0, s.failures)
        assertTrue(s.safeMode)
        // A later normal start doesn't add failures.
        s = core.onHomeStart(s, 10_000)
        assertEquals(0, s.failures)
        assertTrue(s.safeMode)
        s = core.exitSafeMode(s)
        assertFalse(s.safeMode)
    }

    @Test fun failuresOutsideTheWindowStartOver() {
        var s = SafeStartup.State(pending = true, failures = 2, lastFailureAtMs = 1_000)
        s = core.onHomeStart(s, 1_000 + SafeStartup.WINDOW_MS + 1)
        assertEquals(1, s.failures)
        assertFalse(s.safeMode)
    }

    @Test fun crashIsCountedOnce() {
        var s = core.onHomeStart(SafeStartup.State(), 1_000)
        s = core.onCrashDuringStart(s, 1_500)
        assertEquals(1, s.failures)
        assertFalse(s.pending)
        s = core.onHomeStart(s, 2_000)
        assertEquals(1, s.failures)
        // A crash after Home drew is not a startup failure.
        val drawn = core.onHomeDrawn(s)
        assertEquals(drawn, core.onCrashDuringStart(drawn, 3_000))
    }

    @Test fun safeModeFallsBackToPersonalWithoutPanels() {
        val view =
            VictorSpaces.resolve(
                selected = "developer",
                layouts = mapOf("personal" to emptySet(), "developer" to setOf(SpacePanel.DEVELOPER_TOOLS)),
                available = setOf(SpacePanel.DEVELOPER_TOOLS),
                safeMode = true,
            )
        assertEquals(VictorSpaces.PERSONAL, view.id)
        assertTrue(view.panels.isEmpty())
    }
}
