package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WorkspacePages
import org.junit.Assert.assertEquals
import org.junit.Test

class UndoRemoveTest {
    private val chrome = WorkspaceItem("com.android.chrome", 2, 1, page = 0)
    private val maps = WorkspaceItem("com.google.android.apps.maps", 0, 0)

    @Test
    fun goesBackToItsCell() {
        val after = WorkspacePages.removeItem(listOf(maps, chrome), chrome.itemId())
        assertEquals(listOf(maps, chrome), WorkspacePages.restoreItem(after, chrome, columns = 4))
    }

    @Test
    fun takenCellMeansNextFreeCell() {
        val squatter = WorkspaceItem("com.other.app", 2, 1, page = 0)
        val out = WorkspacePages.restoreItem(listOf(maps, squatter), chrome, columns = 4)
        val back = out.last()
        assertEquals(chrome.packageName, back.packageName)
        assertEquals(Triple(0, 1, 0), Triple(back.page, back.x, back.y))
    }

    @Test
    fun alreadyBackOrPinnedAgainChangesNothing() {
        val items = listOf(maps, chrome)
        assertEquals(items, WorkspacePages.restoreItem(items, chrome, columns = 4))
        val pinnedElsewhere = listOf(maps, chrome.copy(x = 3, y = 3))
        assertEquals(pinnedElsewhere, WorkspacePages.restoreItem(pinnedElsewhere, chrome, columns = 4))
    }

    @Test
    fun foldersComeBackWithTheirApps() {
        val folder = WorkspaceItem("", 1, 1, kind = WorkspaceItem.KIND_FOLDER, folderId = "f", title = "Work", children = listOf("a.b", "c.d"))
        val out = WorkspacePages.restoreItem(listOf(maps), folder, columns = 4)
        assertEquals(folder, out.last())
    }

    @Test
    fun widgetsAreNotRestored() {
        val widget = WorkspaceItem("", 0, 2, kind = WorkspaceItem.KIND_WIDGET, widgetId = 5, spanX = 2, spanY = 2)
        assertEquals(listOf(maps), WorkspacePages.restoreItem(listOf(maps), widget, columns = 4))
    }

    @Test
    fun indexPutsItBackInTheSameSpotOfTheList() {
        val camera = WorkspaceItem("com.android.camera", 1, 0)
        val before = listOf(maps, chrome, camera)
        val index = before.indexOf(chrome)
        val after = WorkspacePages.removeItem(before, chrome.itemId())
        assertEquals(before, WorkspacePages.restoreItem(after, chrome, columns = 4, index = index))
        // An index past the end (the list shrank meanwhile) just appends.
        assertEquals(listOf(maps, chrome), WorkspacePages.restoreItem(listOf(maps), chrome, columns = 4, index = 9))
    }

    @Test
    fun widgetComesBackWhileItsIdIsHeld() {
        val widget = WorkspaceItem("", 0, 2, kind = WorkspaceItem.KIND_WIDGET, widgetId = 5, spanX = 2, spanY = 2)
        val before = listOf(widget, maps)
        val after = WorkspacePages.removeItem(before, widget.itemId())
        assertEquals(before, WorkspacePages.restoreItem(after, widget, columns = 4, index = 0, allowWidget = true))
    }

    @Test
    fun orphanWidgetIdsAreTheOnesNothingUses() {
        val single = WorkspaceItem("", 0, 0, kind = WorkspaceItem.KIND_WIDGET, widgetId = 5)
        val stack = WorkspaceItem("", 0, 2, kind = WorkspaceItem.KIND_WIDGET, widgetId = 7, children = listOf("8"))
        val orphans = com.victorious.launch.core.launcher.WidgetStacks.orphans(listOf(5, 6, 7, 8, 9, 9), listOf(single, stack, maps), dockWidgetId = 9)
        assertEquals(listOf(6), orphans)
    }
}
