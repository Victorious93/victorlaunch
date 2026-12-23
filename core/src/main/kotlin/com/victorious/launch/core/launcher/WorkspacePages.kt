package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.WorkspaceItem

object WorkspacePages {
    const val DEFAULT_ROWS = 5

    fun pageCount(items: List<WorkspaceItem>): Int =
        (items.maxOfOrNull { it.page } ?: 0) + 1

    fun itemsOnPage(items: List<WorkspaceItem>, page: Int): List<WorkspaceItem> =
        items.filter { it.page == page }

    fun nextEmptySlot(
        items: List<WorkspaceItem>,
        columns: Int,
        rows: Int = DEFAULT_ROWS,
    ): Triple<Int, Int, Int> {
        val cols = columns.coerceIn(3, 6)
        val occupied =
            items
                .filter { it.kind != WorkspaceItem.KIND_WIDGET }
                .map { Triple(it.page, it.x, it.y) }
                .toSet()
        var page = 0
        while (page < 32) {
            for (y in 0 until rows) {
                for (x in 0 until cols) {
                    if (Triple(page, x, y) !in occupied) {
                        return Triple(page, x, y)
                    }
                }
            }
            page++
        }
        return Triple(pageCount(items), 0, 0)
    }

    fun pinApp(
        items: List<WorkspaceItem>,
        packageName: String,
        columns: Int,
        rows: Int = DEFAULT_ROWS,
    ): List<WorkspaceItem> {
        if (items.any { it.kind == WorkspaceItem.KIND_APP && it.packageName == packageName }) {
            return items
        }
        val (page, x, y) = nextEmptySlot(items, columns, rows)
        return items + WorkspaceItem(packageName = packageName, x = x, y = y, page = page)
    }

    fun createFolder(
        items: List<WorkspaceItem>,
        firstPackage: String,
        secondPackage: String,
        folderId: String,
        title: String,
        columns: Int,
    ): List<WorkspaceItem> {
        val remaining =
            items.filterNot {
                it.kind == WorkspaceItem.KIND_APP &&
                    (it.packageName == firstPackage || it.packageName == secondPackage)
            }
        val (page, x, y) = nextEmptySlot(remaining, columns)
        return remaining +
            WorkspaceItem(
                packageName = "",
                x = x,
                y = y,
                kind = WorkspaceItem.KIND_FOLDER,
                page = page,
                folderId = folderId,
                title = title,
                children = listOf(firstPackage, secondPackage).distinct(),
            )
    }

    /**
     * A name for a new folder that no folder on home has yet: "Folder", then "Folder 2",
     * "Folder 3" and so on, so the drawer's Add to menu can tell folders apart.
     */
    fun nextFolderTitle(items: List<WorkspaceItem>): String {
        val taken = items.filter { it.kind == WorkspaceItem.KIND_FOLDER }.mapNotNull { it.title?.trim() }.toSet()
        if ("Folder" !in taken) return "Folder"
        var n = 2
        while ("Folder $n" in taken) n++
        return "Folder $n"
    }

    /** Folders on home that [packageName] could be added to (not already inside), in list order. */
    fun foldersWithout(items: List<WorkspaceItem>, packageName: String): List<WorkspaceItem> =
        items.filter { it.kind == WorkspaceItem.KIND_FOLDER && it.folderId != null && packageName !in it.children }

    fun addToFolder(items: List<WorkspaceItem>, folderId: String, packageName: String): List<WorkspaceItem> {
        return items.map { item ->
            if (item.kind == WorkspaceItem.KIND_FOLDER && item.folderId == folderId) {
                if (packageName in item.children) item
                else item.copy(children = item.children + packageName)
            } else {
                item
            }
        }.filterNot { it.kind == WorkspaceItem.KIND_APP && it.packageName == packageName }
    }

    fun removeItem(items: List<WorkspaceItem>, itemId: String): List<WorkspaceItem> =
        items.filterNot { it.itemId() == itemId }

    /**
     * Puts back an app or folder removed from home (Undo). Home pages lay items out in list
     * order, so [index] (where it sat in the list) is what puts it back in the same spot; without
     * it the item goes to the end. Its page and cell are kept when that cell is still free,
     * otherwise it takes the next free cell. A widget comes back only with [allowWidget], used
     * while its widget id is still held (the Undo window). Nothing changes if the item is already
     * back.
     */
    fun restoreItem(
        items: List<WorkspaceItem>,
        removed: WorkspaceItem,
        columns: Int,
        rows: Int = DEFAULT_ROWS,
        index: Int? = null,
        allowWidget: Boolean = false,
    ): List<WorkspaceItem> {
        if (removed.kind == WorkspaceItem.KIND_WIDGET && !allowWidget) return items
        if (items.any { it.itemId() == removed.itemId() }) return items
        if (removed.kind == WorkspaceItem.KIND_APP && items.any { it.kind == WorkspaceItem.KIND_APP && it.packageName == removed.packageName }) {
            return items
        }
        val taken = items.filter { it.kind != WorkspaceItem.KIND_WIDGET }.any { it.page == removed.page && it.x == removed.x && it.y == removed.y }
        val placed =
            if (!taken) {
                removed
            } else {
                val (page, x, y) = nextEmptySlot(items, columns, rows)
                removed.copy(page = page, x = x, y = y)
            }
        val at = (index ?: items.size).coerceIn(0, items.size)
        return items.subList(0, at) + placed + items.subList(at, items.size)
    }

    /**
     * Takes [packageName] out of the folder with [folderItemId]. A folder left with one app turns
     * back into that app's icon in the same spot; an empty folder goes away. The app stays in
     * the drawer either way.
     */
    fun removeFromFolder(items: List<WorkspaceItem>, folderItemId: String, packageName: String): List<WorkspaceItem> =
        items.mapNotNull { item ->
            if (item.kind != WorkspaceItem.KIND_FOLDER || item.itemId() != folderItemId) return@mapNotNull item
            val rest = item.children.filterNot { it == packageName }
            when (rest.size) {
                item.children.size -> item
                0 -> null
                1 ->
                    if (items.any { it.kind == WorkspaceItem.KIND_APP && it.packageName == rest.single() }) {
                        null
                    } else {
                        WorkspaceItem(packageName = rest.single(), x = item.x, y = item.y, page = item.page)
                    }
                else -> item.copy(children = rest)
            }
        }

    /**
     * Moves [packageName] one place left ([delta] < 0) or right inside the folder with
     * [folderItemId], among the apps in [shown] (the folder sheet hides hidden and uninstalled
     * apps, so moves step over those). The first four apps are the folder's preview.
     */
    fun moveInFolder(
        items: List<WorkspaceItem>,
        folderItemId: String,
        packageName: String,
        delta: Int,
        shown: Set<String>,
    ): List<WorkspaceItem> =
        items.map { item ->
            if (item.kind == WorkspaceItem.KIND_FOLDER && item.itemId() == folderItemId) {
                item.copy(children = DockEdit.move(item.children, packageName, delta, shown))
            } else {
                item
            }
        }

    const val MAX_FOLDER_TITLE = 40

    /**
     * Renames the folder with [itemId]. The name is trimmed, line breaks become spaces and it is
     * cut to [MAX_FOLDER_TITLE] characters; a blank name leaves the folder as it was.
     */
    fun renameFolder(items: List<WorkspaceItem>, itemId: String, title: String): List<WorkspaceItem> {
        val name = title.replace(Regex("\\s+"), " ").trim().take(MAX_FOLDER_TITLE).trim()
        if (name.isEmpty()) return items
        return items.map { if (it.kind == WorkspaceItem.KIND_FOLDER && it.itemId() == itemId) it.copy(title = name) else it }
    }
}
