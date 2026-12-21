package com.victorious.launch.core

import com.victorious.launch.core.backup.WorkspaceItem
import com.victorious.launch.core.launcher.SwipeFolders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeFoldersTest {
    private val folder =
        WorkspaceItem(
            packageName = "",
            x = 1,
            y = 2,
            kind = WorkspaceItem.KIND_FOLDER,
            folderId = "f1",
            title = "Social",
            children = listOf("gone.app", "com.whatsapp", "org.telegram"),
        )
    private val installed = setOf("com.whatsapp", "org.telegram")

    @Test
    fun tapOpensFirstLaunchableChildInSwipeMode() {
        assertEquals(SwipeFolders.Tap.OpenApp("com.whatsapp"), SwipeFolders.onTap(folder, true) { it in installed })
        assertEquals(SwipeFolders.Tap.OpenFolder, SwipeFolders.onTap(folder, false) { it in installed })
    }

    @Test
    fun tapFallsBackToFolderWhenNoChildCanOpen() {
        assertEquals(SwipeFolders.Tap.OpenFolder, SwipeFolders.onTap(folder, true) { false })
        assertNull(SwipeFolders.cover(folder.copy(children = emptyList())) { true })
    }

    @Test
    fun swipeOnlyInSwipeMode() {
        assertTrue(SwipeFolders.swipeOpensFolder(true))
        assertFalse(SwipeFolders.swipeOpensFolder(false))
    }

    @Test
    fun keysRoundTripAndToggle() {
        assertEquals("f1", SwipeFolders.key(folder))
        assertEquals("folder-1-2-0", SwipeFolders.key(folder.copy(folderId = null)))
        val keys = SwipeFolders.toggle(emptySet(), "f1") + "f2"
        assertEquals(keys, SwipeFolders.decode(SwipeFolders.encode(keys)))
        assertEquals(setOf("f2"), SwipeFolders.toggle(keys, "f1"))
        assertTrue(SwipeFolders.decode(null).isEmpty())
        assertEquals(setOf("a", "b"), SwipeFolders.decode("a\n\n b \n"))
    }
}
