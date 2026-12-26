package com.victorious.launch

import android.app.Application
import android.os.Process
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.launcher.LaunchableApp
import com.victorious.launch.launcher.createFolderFromApp
import com.victorious.launch.launcher.pinToDock
import com.victorious.launch.prefs.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Home edits that go through AppSettings: what is stored after New folder and after pinning to a
 * full dock. The pure rules are tested in :core; this checks the wiring and the stored result.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class HomeEditStorageTest {
    private lateinit var settings: AppSettings

    private fun app(pkg: String) =
        LaunchableApp(
            packageName = pkg,
            label = pkg.substringAfterLast('.'),
            component = "$pkg/.Main",
            user = Process.myUserHandle(),
            userSerial = 0L,
            isWorkProfile = false,
        )

    @Before
    fun setUp() {
        settings = AppSettings(RuntimeEnvironment.getApplication())
    }

    @Test
    fun newFolderHoldsOnlyThatAppAndLeavesOtherHomeIconsAlone() {
        settings.setWorkspace(listOf(WorkspaceItem("a.other", 0, 0), WorkspaceItem("a.mine", 1, 0)))
        createFolderFromApp(settings, app("a.mine"))
        val stored = settings.launcherPreferences().workspace
        val folder = stored.single { it.kind == WorkspaceItem.KIND_FOLDER }
        assertEquals(listOf("a.mine"), folder.children)
        assertEquals("Folder", folder.title)
        assertEquals(1, stored.count { it.kind == WorkspaceItem.KIND_APP && it.packageName == "a.other" })

        createFolderFromApp(settings, app("a.second"))
        val titles = settings.launcherPreferences().workspace.filter { it.kind == WorkspaceItem.KIND_FOLDER }.map { it.title }
        assertEquals(listOf("Folder", "Folder 2"), titles)
    }

    @Test
    fun fullDockGivesUpAHiddenEntryBeforeAShownApp() {
        val cap = settings.homeLayout().clamped().dockCapacity
        val dock = (1..cap).map { "a.app$it" }
        settings.setDock(dock)
        settings.setHidden(setOf("a.app2"))
        val installed = dock + "a.new"
        val movedOut = pinToDock(settings, app("a.new"), installed)
        assertNull(movedOut)
        assertEquals(dock - "a.app2" + "a.new", settings.launcherPreferences().dock)
    }

    @Test
    fun fullDockNamesTheShownAppThatLeft() {
        val cap = settings.homeLayout().clamped().dockCapacity
        val dock = (1..cap).map { "a.app$it" }
        settings.setDock(dock)
        val movedOut = pinToDock(settings, app("a.new"), dock + "a.new")
        assertEquals("a.app1", movedOut)
        assertEquals(dock.drop(1) + "a.new", settings.launcherPreferences().dock)
    }

    @Test
    fun dockIconsAndDockPagesPersistAndExpandPinCapacity() {
        val cfg = com.victorious.launch.core.launcher.HomeLayoutConfig(dockIcons = 6, dockRows = 1, dockPages = 3)
        settings.setHomeLayout(cfg)
        val loaded = settings.homeLayout()
        assertEquals(6, loaded.dockIcons)
        assertEquals(3, loaded.dockPages)
        assertEquals(18, loaded.dockCapacity)

        val installed = (1..19).map { "a.app$it" }
        for (n in 1..18) {
            val movedOut = pinToDock(settings, app("a.app$n"), installed)
            assertNull("App $n should fit in 18-slot dock", movedOut)
        }
        assertEquals(18, settings.launcherPreferences().dock.size)

        val movedOut = pinToDock(settings, app("a.app19"), installed)
        assertEquals("a.app1", movedOut)
        assertEquals(18, settings.launcherPreferences().dock.size)
        assertEquals("a.app19", settings.launcherPreferences().dock.last())
    }

    @Test
    fun dockPagesSurvivesConfigBackupRoundTripThroughAppSettings() {
        settings.setHomeLayout(com.victorious.launch.core.launcher.HomeLayoutConfig(dockIcons = 7, dockPages = 4))
        val exported = com.victorious.launch.core.backup.ConfigBackupCodec.exportJson(settings.backupPreferences())

        // Reset to defaults, then import the backup.
        settings.setHomeLayout(com.victorious.launch.core.launcher.HomeLayoutConfig())
        assertEquals(5, settings.homeLayout().dockIcons)
        assertEquals(1, settings.homeLayout().dockPages)

        val result = com.victorious.launch.core.backup.ConfigBackupCodec.import(
            live = settings.backupPreferences(),
            incomingJson = exported,
            dryRun = false,
            policy = com.victorious.launch.core.backup.BackupConflictPolicy.OVERWRITE,
            confirmed = true,
        )
        settings.applyPreferences(result.preferences!!)
        assertEquals(7, settings.homeLayout().dockIcons)
        assertEquals(4, settings.homeLayout().dockPages)
    }
}
