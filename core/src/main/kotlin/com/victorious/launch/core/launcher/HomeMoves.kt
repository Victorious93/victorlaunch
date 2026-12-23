package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.WorkspaceItem

/**
 * Rearranging home from an icon's menu. Home pages lay items out in list order, so moving left
 * or right swaps an item with its neighbour on the same page in the list; moving to another page
 * gives it a free cell there and puts it last on that page. Apps and folders move; widgets don't.
 */
object HomeMoves {
    enum class Move { LEFT, RIGHT, PREV_PAGE, NEXT_PAGE }

    const val MAX_PAGE = 31

    /** The list after [move], or [items] unchanged when that move isn't possible. */
    fun move(
        items: List<WorkspaceItem>,
        itemId: String,
        move: Move,
        columns: Int,
        rows: Int = WorkspacePages.DEFAULT_ROWS,
    ): List<WorkspaceItem> {
        val index = items.indexOfFirst { it.itemId() == itemId }
        if (index < 0) return items
        val item = items[index]
        if (item.kind == WorkspaceItem.KIND_WIDGET) return items
        return when (move) {
            Move.LEFT, Move.RIGHT -> swapOnPage(items, index, if (move == Move.LEFT) -1 else 1)
            Move.PREV_PAGE -> toPage(items, index, item.page - 1, columns, rows)
            Move.NEXT_PAGE -> toPage(items, index, item.page + 1, columns, rows)
        }
    }

    /** The moves that would change something for this item, in menu order. */
    fun available(
        items: List<WorkspaceItem>,
        itemId: String,
        columns: Int,
        rows: Int = WorkspacePages.DEFAULT_ROWS,
    ): List<Move> = Move.values().filter { move(items, itemId, it, columns, rows) != items }

    private fun swapOnPage(items: List<WorkspaceItem>, index: Int, step: Int): List<WorkspaceItem> {
        val page = items[index].page
        var other = index + step
        while (other in items.indices && items[other].page != page) other += step
        if (other !in items.indices) return items
        val out = items.toMutableList()
        out[index] = items[other]
        out[other] = items[index]
        return out
    }

    private fun toPage(items: List<WorkspaceItem>, index: Int, target: Int, columns: Int, rows: Int): List<WorkspaceItem> {
        val item = items[index]
        if (target !in 0..MAX_PAGE) return items
        val rest = items.filterIndexed { i, _ -> i != index }
        val targetEmpty = rest.none { it.page == target }
        val aloneHere = rest.none { it.page == item.page }
        // Moving the only item on a page onto an empty page would just leave a blank page behind.
        if (targetEmpty && aloneHere) return items
        val cols = columns.coerceIn(3, 6)
        val taken = rest.filter { it.page == target && it.kind != WorkspaceItem.KIND_WIDGET }.map { it.x to it.y }.toSet()
        val cell =
            (0 until rows.coerceAtLeast(1)).asSequence()
                .flatMap { y -> (0 until cols).asSequence().map { x -> x to y } }
                .firstOrNull { it !in taken }
                ?: return items
        // A folder without its own id is keyed by its cell; keep that key so its lock and tap
        // setting follow it to the new page.
        val keepKey = if (item.kind == WorkspaceItem.KIND_FOLDER && item.folderId == null) item.itemId() else item.folderId
        val moved = item.copy(page = target, x = cell.first, y = cell.second, folderId = keepKey)
        val lastOnTarget = rest.indexOfLast { it.page == target }
        val at = if (lastOnTarget >= 0) lastOnTarget + 1 else rest.size
        return rest.subList(0, at) + moved + rest.subList(at, rest.size)
    }
}
