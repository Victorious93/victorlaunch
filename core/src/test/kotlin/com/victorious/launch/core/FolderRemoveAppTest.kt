package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.WorkspacePages
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderRemoveAppTest {
    private val maps = WorkspaceItem("com.maps", 0, 0)
    private fun folder(vararg apps: String) =
        WorkspaceItem("", 1, 2, kind = WorkspaceItem.KIND_FOLDER, page = 1, folderId = "f", title = "Tools", children = apps.toList())

    @Test
    fun takesOneAppOut() {
        val f = folder("a.a", "b.b", "c.c")
        val out = WorkspacePages.removeFromFolder(listOf(maps, f), f.itemId(), "b.b")
        assertEquals(listOf("a.a", "c.c"), out[1].children)
    }

    @Test
    fun lastTwoBecomeAnAppIconInTheSameSpot() {
        val f = folder("a.a", "b.b")
        val out = WorkspacePages.removeFromFolder(listOf(maps, f), f.itemId(), "a.a")
        assertEquals(listOf(maps, WorkspaceItem("b.b", 1, 2, page = 1)), out)
    }

    @Test
    fun remainingAppAlreadyOnHomeJustDropsTheFolder() {
        val f = folder("a.a", "com.maps")
        assertEquals(listOf(maps), WorkspacePages.removeFromFolder(listOf(maps, f), f.itemId(), "a.a"))
    }

    @Test
    fun emptyFolderGoesAwayAndUnknownAppChangesNothing() {
        val single = folder("a.a")
        assertEquals(listOf(maps), WorkspacePages.removeFromFolder(listOf(maps, single), single.itemId(), "a.a"))
        val f = folder("a.a", "b.b")
        assertEquals(listOf(maps, f), WorkspacePages.removeFromFolder(listOf(maps, f), f.itemId(), "z.z"))
    }
}
