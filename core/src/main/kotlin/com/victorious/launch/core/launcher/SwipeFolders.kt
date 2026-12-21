package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.WorkspaceItem

/**
 * Swipe-to-open folders, Nova style. A folder in swipe mode acts like its first app: a tap opens
 * that app and a swipe up opens the folder. Other folders open on tap as before. The folders in
 * swipe mode are kept as a set of folder keys, one per line.
 */
object SwipeFolders {
    sealed interface Tap {
        data class OpenApp(val packageName: String) : Tap

        data object OpenFolder : Tap
    }

    /** Stable key for a folder: its id, or its slot when an older layout has none. */
    fun key(item: WorkspaceItem): String = item.folderId ?: item.itemId()

    fun encode(keys: Set<String>): String = keys.filter { it.isNotBlank() && '\n' !in it }.sorted().joinToString("\n")

    fun decode(raw: String?): Set<String> =
        raw.orEmpty().lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun toggle(keys: Set<String>, key: String): Set<String> = if (key in keys) keys - key else keys + key

    /** The app a tap opens: the first child that is installed and not hidden. */
    fun cover(item: WorkspaceItem, isLaunchable: (String) -> Boolean): String? =
        item.children.firstOrNull { it.isNotBlank() && isLaunchable(it) }

    /**
     * What a tap does. A folder in swipe mode opens its cover app; with no launchable child it
     * falls back to opening the folder, so a tap never does nothing.
     */
    fun onTap(item: WorkspaceItem, swipeMode: Boolean, isLaunchable: (String) -> Boolean): Tap {
        if (!swipeMode) return Tap.OpenFolder
        return cover(item, isLaunchable)?.let { Tap.OpenApp(it) } ?: Tap.OpenFolder
    }

    /** Whether a swipe up opens the folder: only in swipe mode. */
    fun swipeOpensFolder(swipeMode: Boolean): Boolean = swipeMode
}
