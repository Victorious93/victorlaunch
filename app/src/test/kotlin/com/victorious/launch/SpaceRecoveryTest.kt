package com.victorious.launch

import android.app.Application
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.SafeStartup
import com.victorious.launch.core.launcher.SpaceImportPreview
import com.victorious.launch.core.launcher.SpaceLayoutExport
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.prefs.AppSettings.HomeSpace.DEVELOPER
import com.victorious.launch.prefs.AppSettings.HomeSpace.PERSONAL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class SpaceRecoveryTest {
    private lateinit var settings: AppSettings
    private val context: Application get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("launcher", 0)

    private val widget = WorkspaceItem("", 3, 3, kind = WorkspaceItem.KIND_WIDGET, widgetId = 55)
    private val folder =
        WorkspaceItem("", 1, 0, kind = WorkspaceItem.KIND_FOLDER, folderId = "f1", title = "Tools", children = listOf("com.a.term"))

    @Before fun setup() {
        prefs.edit().clear().apply()
        context.getSharedPreferences("pairing", 0).edit().clear().apply()
        settings = AppSettings(context)
    }

    private fun seed() {
        settings.setDock(listOf("com.a.phone"))
        settings.setWorkspace(listOf(WorkspaceItem("com.a.mail", 0, 0), folder, widget))
        settings.setDockWidgetId(42)
        settings.setHidden(setOf("com.a.secret"))
        val dev = settings.forHome(DEVELOPER)
        dev.setDock(listOf("com.a.term"))
        dev.setWorkspace(listOf(WorkspaceItem("com.a.term", 1, 1, page = 1)))
        dev.setHomeLayout(dev.homeLayout().copy(extraPages = 2))
        assertTrue(settings.selectSpace(DEVELOPER))
    }

    @Test fun exportPreviewImportRoundTripKeepsWidgetsAndPrivacy() {
        seed()
        val json = settings.exportSpaceLayouts()
        assertFalse(json.contains("widget"))
        assertFalse(json.contains("com.a.secret"))
        assertFalse(json.contains("42"))

        // Change both Spaces, then import the export back.
        settings.setDock(listOf("com.a.other"))
        settings.setWorkspace(listOf(widget))
        settings.forHome(DEVELOPER).setDock(emptyList())
        val preview = SpaceLayoutExport.preview(json) as SpaceImportPreview.Ready
        assertEquals(2, preview.summaries.size)
        assertTrue(settings.applySpaceImport(preview.spaces))

        val reopened = AppSettings(context)
        assertEquals(listOf("com.a.phone"), reopened.spaceLayout(PERSONAL)!!.dock)
        val items = reopened.spaceLayout(PERSONAL)!!.items
        assertTrue(items.contains(folder))
        assertTrue(items.contains(WorkspaceItem("com.a.mail", 0, 0)))
        // The widget on this phone stayed, with its id.
        assertTrue(items.contains(widget))
        assertEquals(42, reopened.dockWidgetId())
        assertEquals(listOf("com.a.term"), reopened.spaceLayout(DEVELOPER)!!.dock)
        assertEquals(2, reopened.forHome(DEVELOPER).homeLayout().extraPages)
        assertEquals(listOf("com.a.secret"), reopened.launcherPreferences().hiddenPackages)
        assertEquals(DEVELOPER, reopened.selectedSpace())
    }

    @Test fun refusedFilesChangeNothing() {
        seed()
        val before = settings.storedSpaces()
        listOf("{broken", """{"schemaVersion":1,"dock":[]}""", """{"format":"victorlaunch.spaces","schemaVersion":7,"spaces":[]}""").forEach {
            assertTrue(SpaceLayoutExport.preview(it) is SpaceImportPreview.Refused)
        }
        assertEquals(before, settings.storedSpaces())
        assertFalse(settings.hasLastWorkingLayout())
    }

    @Test fun importKeepsLastWorkingLayoutForOneTapRollBack() {
        seed()
        val before = settings.storedSpaces()
        val incoming =
            """{"format":"victorlaunch.spaces","schemaVersion":1,"spaces":[
               {"id":"personal","dock":["com.b.new"],"mainPage":0,"extraPages":0,"workspace":[{"packageName":"com.b.new","x":0,"y":0}]},
               {"id":"developer","dock":[],"workspace":[]}]}"""
        val preview = SpaceLayoutExport.preview(incoming) as SpaceImportPreview.Ready
        assertTrue(settings.applySpaceImport(preview.spaces))
        assertEquals(listOf("com.b.new"), settings.spaceLayout(PERSONAL)!!.dock)
        assertTrue(settings.spaceLayout(DEVELOPER)!!.dock.isEmpty())
        assertTrue(settings.hasLastWorkingLayout())
        assertEquals(before, settings.lastWorkingLayout())
        assertTrue(settings.isLastWorkingHeld())

        // A clean draw after the import doesn't replace the kept pre-import layout.
        settings.commitKnownGoodLayout()
        assertEquals(before, settings.lastWorkingLayout())

        assertTrue(settings.restoreLastWorkingLayout())
        val after = AppSettings(context).storedSpaces()
        assertEquals(before, after)
        assertEquals(42, settings.dockWidgetId())
        assertEquals(DEVELOPER, settings.selectedSpace())
        // The roll back can itself be undone.
        assertEquals(listOf("com.b.new"), settings.lastWorkingLayout()!!.spaces["personal"]!!.layout.dock)
    }

    @Test fun importOfOneSpaceLeavesTheOtherAlone() {
        seed()
        val dev = settings.spaceLayout(DEVELOPER)
        val preview =
            SpaceLayoutExport.preview(
                """{"format":"victorlaunch.spaces","schemaVersion":1,"spaces":[{"id":"personal","dock":["com.b"],"workspace":[]}]}""",
            ) as SpaceImportPreview.Ready
        assertTrue(settings.applySpaceImport(preview.spaces))
        assertEquals(dev, settings.spaceLayout(DEVELOPER))
        assertEquals(listOf("com.b"), settings.spaceLayout(PERSONAL)!!.dock)
    }

    @Test fun cleanDrawsCommitKnownGoodLayout() {
        seed()
        assertFalse(settings.hasLastWorkingLayout())
        settings.commitKnownGoodLayout()
        assertEquals(settings.storedSpaces(), settings.lastWorkingLayout())
        settings.setDock(listOf("com.a.changed"))
        settings.commitKnownGoodLayout()
        assertEquals(listOf("com.a.changed"), settings.lastWorkingLayout()!!.spaces["personal"]!!.layout.dock)
    }

    @Test fun damagedKeptLayoutIsNotRestored() {
        seed()
        prefs.edit().putString("spaces.recovery.last_working", "[").apply()
        val before = settings.storedSpaces()
        assertFalse(settings.hasLastWorkingLayout())
        assertFalse(settings.restoreLastWorkingLayout())
        assertEquals(before, settings.storedSpaces())
        assertNull(settings.lastWorkingLayout())
    }

    @Test fun repeatedStartupFailuresEnterSafeModeUntilHomeDrawsAndUserLeaves() {
        seed()
        fun start() = settings.setSafeStartupState(SafeStartup.onHomeStart(settings.safeStartupState(), System.currentTimeMillis()))
        fun drew() = settings.setSafeStartupState(SafeStartup.onHomeDrawn(settings.safeStartupState()))
        start(); drew()
        assertFalse(settings.isSafeStartup())
        // Three starts in a row that never draw.
        start(); start(); start()
        assertFalse(AppSettings(context).isSafeStartup())
        start()
        assertTrue(AppSettings(context).isSafeStartup())
        // Safe Mode shows Personal without changing the saved choice.
        assertEquals(DEVELOPER, settings.selectedSpace())
        drew()
        assertTrue(settings.isSafeStartup())
        assertEquals(0, settings.safeStartupState().failures)
        settings.setSafeStartupState(SafeStartup.exitSafeMode(settings.safeStartupState()))
        assertFalse(AppSettings(context).isSafeStartup())
    }
}
