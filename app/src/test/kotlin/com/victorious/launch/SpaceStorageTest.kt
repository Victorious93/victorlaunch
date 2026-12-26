package com.victorious.launch

import android.app.Application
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
}
