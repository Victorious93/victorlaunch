package com.victorious.launch

import android.app.Application
import com.victorious.launch.core.launcher.SpacePanel
import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.prefs.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import com.victorious.launch.prefs.AppSettings.HomeSpace.*
import com.victorious.launch.prefs.AppSettings.SpaceLayout
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config


@RunWith(RobolectricTestRunner::class)
@Config(sdk = [27], application = Application::class)
class SpaceStorageTest {
    private lateinit var settings: AppSettings

    private val context: Application get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("launcher", 0)
    private val dev = SpaceLayout(listOf("tools@work7"), listOf(WorkspaceItem("terminal", 1, 2, page = 2)))

    @Before fun setup() {
        prefs.edit().clear().apply()
        settings = AppSettings(context)
    }

    @Test fun personalRemainsInPlaceAcrossSwitches() {
        settings.setDock(listOf("phone"))
        settings.setWorkspace(listOf(WorkspaceItem("mail", 0, 1)))
        val personal = settings.spaceLayout(PERSONAL)
        assertEquals(SpaceLayout(emptyList(), emptyList()), settings.spaceLayout(DEVELOPER))
        assertTrue(settings.saveDeveloperLayout(dev))
        assertTrue(settings.selectSpace(DEVELOPER))
        val reopened = AppSettings(context)
        assertEquals(DEVELOPER, reopened.selectedSpace())
        assertEquals(dev, reopened.spaceLayout(DEVELOPER))
        assertTrue(reopened.selectSpace(PERSONAL))
        assertEquals(personal, reopened.spaceLayout(PERSONAL))
        assertEquals(listOf("phone"), reopened.launcherPreferences().dock)
    }

    @Test fun scopedEditsKeepTheirOriginalDestination() {
        val developer = settings.forHome(DEVELOPER)
        settings.setDock(listOf("phone"))
        settings.setDockWidgetId(42)
        assertTrue(settings.selectSpace(DEVELOPER))
        developer.setDock(dev.dock)
        developer.setDockWidgetId(73)
        developer.setHomeLayout(developer.homeLayout().copy(extraPages = 2))
        assertTrue(settings.selectSpace(PERSONAL))
        developer.setWorkspace(dev.items)
        assertEquals(dev.items, developer.launcherPreferences().workspace)
        assertTrue(settings.launcherPreferences().workspace.isEmpty())
        assertEquals(listOf("phone"), settings.launcherPreferences().dock)
        assertEquals(dev.dock, developer.launcherPreferences().dock)
        assertEquals(42, settings.dockWidgetId())
        assertEquals(73, developer.dockWidgetId())
        assertEquals(2, developer.homeLayout().extraPages)
        assertEquals(0, settings.homeLayout().extraPages)
    }

    @Test fun corruptDestinationIsRefused() {
        prefs.edit().putString("spaces.developer.workspace", "[").apply()
        assertNull(settings.spaceLayout(DEVELOPER))
        assertFalse(settings.selectSpace(DEVELOPER))
        prefs.edit().putString("spaces.selected", "developer").apply()
        assertEquals(PERSONAL, settings.selectedSpace())
    }

    @Test fun cannotCopyWidgetOrEditLockedLayout() {
        assertTrue(settings.saveDeveloperLayout(dev))
        val widget = WorkspaceItem("", 0, 0, kind = WorkspaceItem.KIND_WIDGET, widgetId = 5)
        assertFalse(settings.saveDeveloperLayout(dev.copy(items = listOf(widget))))
        settings.setHomeLayout(settings.homeLayout().copy(layoutLocked = true))
        assertFalse(settings.saveDeveloperLayout(dev.copy(dock = emptyList())))
        assertEquals(dev, settings.spaceLayout(DEVELOPER))
    }

    @Test fun corruptDockIsRefused() {
        prefs.edit().putString("spaces.developer.dock", "{").apply()
        assertNull(settings.spaceLayout(DEVELOPER))
        assertFalse(settings.selectSpace(DEVELOPER))
        prefs.edit().putString("spaces.selected", "developer").apply()
        assertEquals(PERSONAL, settings.selectedSpace())
    }

    @Test fun globalAndPrivacySettingsStaySharedAcrossSpaces() {
        val developer = settings.forHome(DEVELOPER)
        settings.setHidden(setOf("com.example.secret"))
        settings.setLocked(setOf("com.example.bank"))
        settings.setHomeLayout(settings.homeLayout().copy(layoutLocked = true, mainPage = 1, extraPages = 2))
        developer.setHomeLayout(developer.homeLayout().copy(mainPage = 0, extraPages = 3))

        assertEquals(listOf("com.example.secret"), developer.launcherPreferences().hiddenPackages)
        assertEquals(listOf("com.example.bank"), developer.launcherPreferences().lockedPackages)
        assertTrue(developer.homeLayout().layoutLocked)
        assertEquals(1, settings.homeLayout().mainPage)
        assertEquals(2, settings.homeLayout().extraPages)
        assertEquals(0, developer.homeLayout().mainPage)
        assertEquals(3, developer.homeLayout().extraPages)
    }

    @Test fun dockCapacityAndPagesAreSharedWhileDockAppsStayPerSpace() {
        val developer = settings.forHome(DEVELOPER)
        assertTrue(settings.saveDeveloperLayout(dev))
        settings.setDock(listOf("phone", "mail", "camera", "maps", "clock"))
        settings.setHomeLayout(settings.homeLayout().copy(dockIcons = 4, dockRows = 1, dockPages = 3))

        for (space in listOf(settings, developer)) {
            val look = space.homeLayout().clamped()
            assertEquals(4, look.dockIcons)
            assertEquals(3, look.dockPages)
            assertEquals(12, look.dockCapacity)
        }
        assertEquals(listOf("phone", "mail", "camera", "maps", "clock"), settings.launcherPreferences().dock)
        assertEquals(dev.dock, developer.launcherPreferences().dock)
        val pages = developer.homeLayout().dockPagesOf(settings.launcherPreferences().dock)
        assertEquals(3, pages.size)
        assertEquals(listOf(listOf("phone", "mail", "camera", "maps")), pages[0])
        assertEquals(listOf(listOf("clock")), pages[1])
        assertEquals(emptyList<List<String>>(), pages[2])
    }

    @Test fun restoreSwapsOnlyTheChosenSpaceAndCanBeUndone() {
        settings.setDock(listOf("phone"))
        val developer = settings.forHome(DEVELOPER)
        developer.setDock(dev.dock)
        developer.setWorkspace(dev.items)
        developer.setHomeLayout(developer.homeLayout().copy(extraPages = 2))
        assertTrue(developer.saveRestorePoint())
        assertNull(settings.restorePoint())
        developer.setDock(emptyList())
        developer.setWorkspace(emptyList())
        developer.setHomeLayout(developer.homeLayout().copy(extraPages = 1))
        val fresh = AppSettings(context).forHome(DEVELOPER)
        assertTrue(fresh.restoreLayout(requireNotNull(fresh.restorePoint())))
        assertEquals(dev, fresh.spaceLayout(DEVELOPER))
        assertEquals(2, fresh.homeLayout().extraPages)
        assertEquals(listOf("phone"), settings.launcherPreferences().dock)
        assertTrue(fresh.restoreLayout(requireNotNull(fresh.restorePoint())))
        assertEquals(SpaceLayout(emptyList(), emptyList()), fresh.spaceLayout(DEVELOPER))
        assertEquals(1, fresh.homeLayout().extraPages)
    }

    @Test fun stalePreviewLockAndMalformedSnapshotCannotReplaceLiveData() {
        settings.saveRestorePoint()
        val stale = requireNotNull(settings.restorePoint())
        settings.setDock(listOf("mail"))
        settings.saveRestorePoint()
        val latest = requireNotNull(settings.restorePoint())
        assertFalse(settings.restoreLayout(stale))
        settings.setHomeLayout(settings.homeLayout().copy(layoutLocked = true))
        assertFalse(settings.restoreLayout(latest))
        prefs.edit().putString("spaces.personal.restore.v1.workspace", "[").apply()
        assertNull(settings.restorePoint())
        assertEquals(listOf("mail"), settings.launcherPreferences().dock)
    }

    @Test fun removedStackChildCannotBeRestored() {
        val widget = WorkspaceItem("", 0, 0, kind = WorkspaceItem.KIND_WIDGET, widgetId = 3, children = listOf("7"))
        settings.setWorkspace(listOf(widget))
        settings.saveRestorePoint()
        settings.setWorkspace(listOf(widget.copy(children = emptyList())))
        assertFalse(settings.restoreLayout(requireNotNull(settings.restorePoint())))
        assertTrue(settings.launcherPreferences().workspace.single().children.isEmpty())
    }

    @Test fun panelsAndNotesStayLocalAndRespectRecovery() {
        val dev = settings.forHome(DEVELOPER)
        assertTrue(settings.visiblePanels().isEmpty())
        assertFalse(settings.saveShelfNote("before opt-in"))
        assertTrue(dev.setPanels(setOf(SpacePanel.SHELF, SpacePanel.DEVELOPER_TOOLS)))
        assertTrue(dev.saveShelfNote("device notes"))
        assertFalse(dev.saveShelfNote("x".repeat(AppSettings.SHELF_LIMIT + 1)))
        assertEquals("", settings.shelfNote())
        assertTrue(settings.setPanels(setOf(SpacePanel.SEARCH)))
        assertEquals(setOf(SpacePanel.SEARCH), AppSettings(context).visiblePanels())
        assertFalse(dev.backupSettings().values.any { it.content.contains("device notes") })
        settings.setSafeStartupState(settings.safeStartupState().copy(safeMode = true))
        assertTrue(dev.visiblePanels().isEmpty())
        assertEquals("", dev.shelfNote())
        assertFalse(dev.saveShelfNote("changed"))
        assertFalse(settings.setPanels(emptySet()))
        settings.setSafeStartupState(settings.safeStartupState().copy(safeMode = false))
        assertEquals("device notes", AppSettings(context).forHome(DEVELOPER).shelfNote())
        assertTrue(dev.saveShelfNote(" "))
        assertEquals("", dev.shelfNote())
    }

    @Test fun noUnverifiedCompanionAndNoChangesWhileLocked() {
        assertFalse(settings.setPanels(setOf(SpacePanel.AI, SpacePanel.FLEET)))
        settings.setHomeLayout(settings.homeLayout().copy(layoutLocked = true))
        assertFalse(settings.setPanels(setOf(SpacePanel.SEARCH)))
        assertTrue(settings.visiblePanels().isEmpty())
    }
}
