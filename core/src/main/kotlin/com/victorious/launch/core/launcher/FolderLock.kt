package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.WorkspaceItem

/**
 * Locked home folders (LauncherPreferences.lockedFolders). A locked folder asks for biometrics
 * before it opens, and in swipe mode before its first app opens too. Folders are keyed by their
 * workspace item id, so a folder without a folderId still has a stable key.
 */
object FolderLock {
    fun key(item: WorkspaceItem): String = item.itemId()

    fun isLocked(item: WorkspaceItem, locked: Collection<String>): Boolean =
        item.kind == WorkspaceItem.KIND_FOLDER && key(item) in locked

    fun toggle(locked: Collection<String>, item: WorkspaceItem): List<String> {
        val k = key(item)
        return if (k in locked) locked.filterNot { it == k } else locked.toList() + k
    }

    /** Drops keys of folders that are no longer on home, so a new folder never inherits a lock by accident. */
    fun prune(locked: Collection<String>, workspace: List<WorkspaceItem>): List<String> {
        val present = workspace.filter { it.kind == WorkspaceItem.KIND_FOLDER }.map { key(it) }.toSet()
        return locked.filter { it in present }.distinct()
    }
}
