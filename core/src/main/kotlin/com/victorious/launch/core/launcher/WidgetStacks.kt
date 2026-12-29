package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.WorkspaceItem

/**
 * Widget stacks, Smart Launcher style: several widgets in one workspace slot that you swipe
 * through. A stack is an ordinary [WorkspaceItem.KIND_WIDGET] item whose [WorkspaceItem.children]
 * hold the extra AppWidget ids as strings, so old prefs and backups read unchanged and a stack of
 * one is just a widget. The item keeps its [WorkspaceItem.itemId] (from the first widget id).
 */
object WidgetStacks {
    const val MAX_SIZE = 8

    /** Every widget id in the slot, first one first. Empty for non-widget items. */
    fun ids(item: WorkspaceItem): List<Int> {
        if (item.kind != WorkspaceItem.KIND_WIDGET) return emptyList()
        val first = item.widgetId ?: return emptyList()
        return (listOf(first) + item.children.mapNotNull { it.toIntOrNull() }).distinct()
    }

    fun isStack(item: WorkspaceItem): Boolean = ids(item).size > 1

    /**
     * Widget ids the host still holds that nothing on home or in the dock uses: left behind when
     * VictorLaunch stopped between removing a widget and its Undo running out. Safe to delete.
     */
    fun orphans(
        hostIds: Collection<Int>,
        workspace: List<WorkspaceItem>,
        dockWidgetId: Int?,
        /** Ids held elsewhere, like the widget page. */
        alsoUsed: Collection<Int> = emptyList(),
    ): List<Int> {
        val used = workspace.flatMap { ids(it) }.toMutableSet()
        dockWidgetId?.let { used += it }
        used += alsoUsed
        return hostIds.filterNot { it in used }.distinct()
    }

    fun canAdd(item: WorkspaceItem): Boolean = item.kind == WorkspaceItem.KIND_WIDGET && ids(item).size < MAX_SIZE

    /** Adds [widgetId] to the stack at [itemId]. Unchanged when the item is missing, full or already holds it. */
    fun add(items: List<WorkspaceItem>, itemId: String, widgetId: Int): List<WorkspaceItem> =
        items.map { item ->
            if (item.itemId() != itemId || !canAdd(item) || widgetId in ids(item)) {
                item
            } else {
                item.copy(children = ids(item).drop(1).map { it.toString() } + widgetId.toString())
            }
        }

    /**
     * Removes one widget from the stack at [itemId]. If it was the first widget, the next one takes
     * its place; if it was the only one, the whole item goes. Returns the new list and whether the
     * id was found, so the caller frees the AppWidget id only when it was.
     */
    fun remove(items: List<WorkspaceItem>, itemId: String, widgetId: Int): Pair<List<WorkspaceItem>, Boolean> {
        var found = false
        val out =
            items.mapNotNull { item ->
                if (item.itemId() != itemId) return@mapNotNull item
                val all = ids(item)
                if (widgetId !in all) return@mapNotNull item
                found = true
                val left = all - widgetId
                if (left.isEmpty()) null else item.copy(widgetId = left.first(), children = left.drop(1).map { it.toString() })
            }
        return out to found
    }

    /** Moves [widgetId] to the front of its stack, so it shows first. */
    fun bringToFront(items: List<WorkspaceItem>, itemId: String, widgetId: Int): List<WorkspaceItem> =
        items.map { item ->
            val all = ids(item)
            if (item.itemId() != itemId || widgetId !in all) {
                item
            } else {
                val order = listOf(widgetId) + (all - widgetId)
                item.copy(widgetId = order.first(), children = order.drop(1).map { it.toString() })
            }
        }
}
