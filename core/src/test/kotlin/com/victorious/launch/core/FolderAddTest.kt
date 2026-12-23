package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WorkspacePages
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderAddTest {
    private fun folder(id: String, title: String, vararg kids: String, x: Int = 0) =
        WorkspaceItem(packageName = "", x = x, y = 0, kind = WorkspaceItem.KIND_FOLDER, folderId = id, title = title, children = kids.toList())

    @Test
    fun newFolderHoldsOnlyTheChosenApp() {
        val home = listOf(WorkspaceItem(packageName = "a.other", x = 0, y = 0), WorkspaceItem(packageName = "a.mine", x = 1, y = 0))
        val out = WorkspacePages.createFolder(home, "a.mine", "a.mine", "f1", "Folder", 4)
        val made = out.single { it.kind == WorkspaceItem.KIND_FOLDER }
        assertEquals(listOf("a.mine"), made.children)
        // The unrelated home app stays where it was.
        assertEquals(1, out.count { it.kind == WorkspaceItem.KIND_APP && it.packageName == "a.other" })
        assertEquals(0, out.count { it.kind == WorkspaceItem.KIND_APP && it.packageName == "a.mine" })
    }

    @Test
    fun titlesCountUpPastTakenNames() {
        assertEquals("Folder", WorkspacePages.nextFolderTitle(emptyList()))
        assertEquals("Folder 2", WorkspacePages.nextFolderTitle(listOf(folder("f1", "Folder"))))
        assertEquals("Folder 3", WorkspacePages.nextFolderTitle(listOf(folder("f1", "Folder"), folder("f2", "Folder 2", x = 1))))
        assertEquals("Folder", WorkspacePages.nextFolderTitle(listOf(folder("f1", "Games"))))
    }

    @Test
    fun addListSkipsFoldersThatAlreadyHoldTheApp() {
        val home = listOf(folder("f1", "Work", "a.mail"), folder("f2", "Games", "a.chess", x = 1))
        assertEquals(listOf("f2"), WorkspacePages.foldersWithout(home, "a.mail").map { it.folderId })
    }

    @Test
    fun addingMovesTheAppIntoTheFolder() {
        val home = listOf(folder("f1", "Work", "a.mail"), WorkspaceItem(packageName = "a.docs", x = 1, y = 0))
        val out = WorkspacePages.addToFolder(home, "f1", "a.docs")
        assertEquals(listOf("a.mail", "a.docs"), out.single().children)
    }

    @Test
    fun appsMoveInsideAFolderSkippingOnesTheSheetHides() {
        val home = listOf(folder("f1", "Work", "a.mail", "a.hidden", "a.docs", "a.chat"))
        val shown = setOf("a.mail", "a.docs", "a.chat")
        val out = WorkspacePages.moveInFolder(home, "f1", "a.mail", 1, shown)
        assertEquals(listOf("a.docs", "a.hidden", "a.mail", "a.chat"), out.single().children)
        // Already first: nothing changes.
        assertEquals(home, WorkspacePages.moveInFolder(home, "f1", "a.mail", -1, shown))
    }
}
