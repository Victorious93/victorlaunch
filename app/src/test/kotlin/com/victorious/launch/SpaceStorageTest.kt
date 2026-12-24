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
}
