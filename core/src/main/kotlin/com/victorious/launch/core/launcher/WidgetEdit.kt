package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.WorkspaceItem
import kotlin.math.roundToInt

/**
 * Moving and resizing a widget slot that is already on home. Home pages lay items out in list
 * order, so "moving" a widget means changing where it sits in that list on its page, and
 * "resizing" means changing its [WorkspaceItem.spanX] and [WorkspaceItem.spanY] in grid cells.
 * Everything here returns the list unchanged when the change isn't possible.
 */
object WidgetEdit {
    /** Tallest a widget can be, in home rows (also the backup format's span limit). */
    const val MAX_SPAN_Y = 6

    fun maxSpanX(columns: Int): Int = columns.coerceIn(3, 6)

    fun maxSpanY(rows: Int): Int = rows.coerceIn(1, MAX_SPAN_Y)

    /** Sets the slot at [itemId] to [spanX] × [spanY] cells, kept inside the grid. */
    fun resize(
        items: List<WorkspaceItem>,
        itemId: String,
        spanX: Int,
        spanY: Int,
        columns: Int,
        rows: Int = WorkspacePages.DEFAULT_ROWS,
    ): List<WorkspaceItem> {
        val w = spanX.coerceIn(1, maxSpanX(columns))
        val h = spanY.coerceIn(1, maxSpanY(rows))
        var changed = false
        val out =
            items.map { item ->
                if (item.itemId() != itemId || item.kind != WorkspaceItem.KIND_WIDGET) {
                    item
                } else if (item.spanX == w && item.spanY == h) {
                    item
                } else {
                    changed = true
                    item.copy(spanX = w, spanY = h)
                }
            }
        return if (changed) out else items
    }

    /** Grows or shrinks the slot at [itemId] by [dx] columns and [dy] rows. */
    fun resizeBy(
        items: List<WorkspaceItem>,
        itemId: String,
        dx: Int,
        dy: Int,
        columns: Int,
        rows: Int = WorkspacePages.DEFAULT_ROWS,
    ): List<WorkspaceItem> {
        val item = items.firstOrNull { it.itemId() == itemId && it.kind == WorkspaceItem.KIND_WIDGET } ?: return items
        return resize(items, itemId, item.spanX + dx, item.spanY + dy, columns, rows)
    }

    /**
     * Whole cells a drag of [dragPx] covers, where one cell plus its gap is [cellPx]. A drag past
     * half a cell counts as one, so a small wobble changes nothing.
     */
    fun cellsFor(dragPx: Float, cellPx: Float): Int = if (cellPx <= 0f) 0 else (dragPx / cellPx).roundToInt()

    /**
     * Moves the item at [itemId] to where [targetId] sits on the same page, as when you drop a
     * widget on another item: dropped on a later item it goes after it, on an earlier one before
     * it. Items on other pages keep their places.
     */
    fun moveTo(items: List<WorkspaceItem>, itemId: String, targetId: String): List<WorkspaceItem> {
        if (itemId == targetId) return items
        val from = items.indexOfFirst { it.itemId() == itemId }
        val to = items.indexOfFirst { it.itemId() == targetId }
        if (from < 0 || to < 0 || items[from].page != items[to].page) return items
        val out = items.toMutableList()
        val moving = out.removeAt(from)
        out.add(to, moving)
        return out
    }
}
