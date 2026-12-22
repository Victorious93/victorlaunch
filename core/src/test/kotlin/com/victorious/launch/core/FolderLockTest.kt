package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.FolderLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderLockTest {
    private val folder = WorkspaceItem("", 0, 0, kind = WorkspaceItem.KIND_FOLDER, folderId = "f1", title = "Bank", children = listOf("a.b"))
    private val app = WorkspaceItem("a.c", 1, 0)

    @Test
    fun toggleLocksAndUnlocks() {
        val locked = FolderLock.toggle(emptyList(), folder)
        assertTrue(FolderLock.isLocked(folder, locked))
        assertFalse(FolderLock.isLocked(folder, FolderLock.toggle(locked, folder)))
    }

    @Test
    fun onlyFoldersCanBeLocked() {
        assertFalse(FolderLock.isLocked(app, listOf(app.itemId())))
    }

    @Test
    fun pruneDropsFoldersThatAreGone() {
        val other = folder.copy(folderId = "f2")
        val locked = listOf(FolderLock.key(folder), FolderLock.key(other), FolderLock.key(folder))
        assertEquals(listOf(FolderLock.key(folder)), FolderLock.prune(locked, listOf(folder, app)))
    }
}
