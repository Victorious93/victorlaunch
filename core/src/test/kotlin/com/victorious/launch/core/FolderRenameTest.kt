package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WorkspacePages
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderRenameTest {
    private val folder = WorkspaceItem("", 0, 0, kind = WorkspaceItem.KIND_FOLDER, folderId = "f1", title = "Folder", children = listOf("a.b"))
    private val app = WorkspaceItem("a.c", 1, 0)
    private val items = listOf(folder, app)

    @Test
    fun renamesOnlyThatFolder() {
        val out = WorkspacePages.renameFolder(items, folder.itemId(), "  Work\n tools ")
        assertEquals("Work tools", out.first().title)
        assertEquals(app, out[1])
    }

    @Test
    fun blankNameKeepsTheOldOne() {
        assertEquals(items, WorkspacePages.renameFolder(items, folder.itemId(), "   "))
    }

    @Test
    fun longNameIsCut() {
        val out = WorkspacePages.renameFolder(items, folder.itemId(), "x".repeat(100))
        assertEquals(WorkspacePages.MAX_FOLDER_TITLE, out.first().title!!.length)
    }

    @Test
    fun anAppIdIsNotAFolder() {
        assertEquals(items, WorkspacePages.renameFolder(items, app.itemId(), "New"))
    }

    @Test
    fun folderWithoutAnIdCanStillBeRenamed() {
        val legacy = folder.copy(folderId = null)
        assertEquals("Games", WorkspacePages.renameFolder(listOf(legacy), legacy.itemId(), "Games").single().title)
    }
}
