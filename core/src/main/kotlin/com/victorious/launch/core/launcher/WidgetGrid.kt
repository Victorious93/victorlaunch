package com.victorious.launch.core.launcher

import com.victorious.launch.core.backup.WorkspaceItem
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Cell positions for home pages that hold a widget you moved or resized.
 *
 * Home pages normally lay items out in list order (a flowing grid). Once you drag a widget to a
 * free cell or resize it from an edge, every item on that page gets a fixed cell ([WorkspaceItem.placed])
 * and the page is drawn by cells, so a widget can sit anywhere there is room, with empty cells around it.
 * Pages nobody edited keep the flowing layout and their stored x/y are ignored, as before.
 */
object WidgetGrid {
    /** A rectangle in grid cells. */
    data class Rect(val x: Int, val y: Int, val spanX: Int, val spanY: Int) {
        val right: Int get() = x + spanX
        val bottom: Int get() = y + spanY

        fun overlaps(o: Rect): Boolean = x < o.right && o.x < right && y < o.bottom && o.y < bottom
    }

    /** Which edge or corner a resize handle moves. */
    enum class Handle { LEFT, TOP, RIGHT, BOTTOM, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    fun spanXOf(item: WorkspaceItem, columns: Int): Int =
        if (item.kind == WorkspaceItem.KIND_WIDGET) item.spanX.coerceIn(1, columns.coerceAtLeast(1)) else 1

    fun spanYOf(item: WorkspaceItem): Int =
        if (item.kind == WorkspaceItem.KIND_WIDGET) item.spanY.coerceIn(1, WidgetEdit.MAX_SPAN_Y) else 1

    fun rectOf(item: WorkspaceItem, columns: Int): Rect = Rect(item.x, item.y, spanXOf(item, columns), spanYOf(item))

    /** True when [page] is drawn by cells: it has items and every one of them has a fixed cell. */
    fun isPositioned(items: List<WorkspaceItem>, page: Int): Boolean {
        val on = items.filter { it.page == page }
        return on.isNotEmpty() && on.all { it.placed }
    }

    /**
     * Where the flowing grid puts each item of a page, in list order: left to right, then the next
     * band of rows. A band is as tall as its tallest widget, like the rows of the flowing grid.
     */
    fun flow(pageItems: List<WorkspaceItem>, columns: Int): List<WorkspaceItem> {
        val cols = columns.coerceAtLeast(1)
        var x = 0
        var y = 0
        var band = 1
        return pageItems.map { item ->
            val sx = spanXOf(item, cols)
            val sy = spanYOf(item)
            if (x + sx > cols) {
                y += band
                x = 0
                band = 1
            }
            val placed = item.copy(x = x, y = y)
            x += sx
            band = maxOf(band, sy)
            if (x >= cols) {
                y += band
                x = 0
                band = 1
            }
            placed
        }
    }

    /**
     * The items of [page] with the cell each one is drawn in: stored cells on a positioned page,
     * otherwise the flowing positions. Items keep their list order.
     */
    fun layout(items: List<WorkspaceItem>, page: Int, columns: Int): List<WorkspaceItem> {
        val on = items.filter { it.page == page }
        if (!isPositioned(items, page)) return flow(on, columns)
        if (valid(on, columns)) return on
        // Damaged or overlapping stored cells: lay the page out again in list order.
        return flow(on, columns)
    }

    private fun valid(on: List<WorkspaceItem>, columns: Int): Boolean {
        val rects = on.map { rectOf(it, columns) }
        if (rects.any { it.x < 0 || it.y < 0 || it.right > columns }) return false
        for (i in rects.indices) for (j in i + 1 until rects.size) if (rects[i].overlaps(rects[j])) return false
        return true
    }

    /** Rows the drawn page needs, at least [rows]. */
    fun rowsUsed(laid: List<WorkspaceItem>, rows: Int): Int =
        maxOf(rows, laid.maxOfOrNull { it.y + spanYOf(it) } ?: 0)

    private fun collides(laid: List<WorkspaceItem>, itemId: String, rect: Rect, columns: Int): Boolean =
        laid.any { it.itemId() != itemId && rectOf(it, columns).overlaps(rect) }

    /** True when [rect] is inside the grid ([columns] × [rows]) and touches no other item on the page. */
    fun fits(laid: List<WorkspaceItem>, itemId: String, rect: Rect, columns: Int, rows: Int): Boolean =
        rect.x >= 0 && rect.y >= 0 && rect.right <= columns && rect.bottom <= rows && !collides(laid, itemId, rect, columns)

    /** Gives every item on [page] the cell it is drawn in now and marks the page positioned. */
    fun materialize(items: List<WorkspaceItem>, page: Int, columns: Int): List<WorkspaceItem> {
        if (isPositioned(items, page) && valid(items.filter { it.page == page }, columns)) return items
        // Match by position in the page list: an app's itemId includes its x/y, which flow changes.
        val laid = layout(items, page, columns)
        var i = 0
        return items.map { item ->
            if (item.page != page) {
                item
            } else {
                val cell = laid[i++]
                item.copy(x = cell.x, y = cell.y, placed = true)
            }
        }
    }

    /**
     * Moves the widget [itemId] so its top-left cell is ([x], [y]). Items on its page get fixed cells
     * first. Nothing changes when the target is outside the grid or overlaps another item.
     */
    fun moveTo(items: List<WorkspaceItem>, itemId: String, x: Int, y: Int, columns: Int, rows: Int): List<WorkspaceItem> {
        val item = items.firstOrNull { it.itemId() == itemId && it.kind == WorkspaceItem.KIND_WIDGET } ?: return items
        val base = materialize(items, item.page, columns)
        val laid = base.filter { it.page == item.page }
        val me = laid.first { it.itemId() == itemId }
        val rect = Rect(x, y, spanXOf(me, columns), spanYOf(me))
        if (me.x == x && me.y == y) return base
        if (!fits(laid, itemId, rect, columns, maxOf(rows, rowsUsed(laid, rows)))) return items
        return base.map { if (it.itemId() == itemId) it.copy(x = x, y = y, placed = true) else it }
    }

    /**
     * Sets the widget [itemId] to the rectangle ([x], [y], [spanX], [spanY]), kept inside the grid.
     * Nothing changes when it would overlap another item.
     */
    fun setRect(
        items: List<WorkspaceItem>,
        itemId: String,
        x: Int,
        y: Int,
        spanX: Int,
        spanY: Int,
        columns: Int,
        rows: Int,
    ): List<WorkspaceItem> {
        val item = items.firstOrNull { it.itemId() == itemId && it.kind == WorkspaceItem.KIND_WIDGET } ?: return items
        val base = materialize(items, item.page, columns)
        val laid = base.filter { it.page == item.page }
        val rect = Rect(x, y, spanX, spanY)
        val limitRows = maxOf(rows, rowsUsed(laid, rows))
        if (spanX < 1 || spanY < 1 || !fits(laid, itemId, rect, columns, limitRows)) return items
        return base.map {
            if (it.itemId() == itemId) it.copy(x = x, y = y, spanX = spanX, spanY = spanY, placed = true) else it
        }
    }

    /** Limits on a widget's size in cells, from its provider. */
    data class Limits(val minSpanX: Int, val minSpanY: Int, val maxSpanX: Int, val maxSpanY: Int, val horizontal: Boolean, val vertical: Boolean)

    /**
     * Size limits in cells for a provider. [minResizeWidthDp] etc. are the provider's minimum resize
     * sizes (0 when unknown), [maxResizeWidthDp] etc. its maximum (0 when none). A widget that can't
     * be resized in a direction keeps its current size there.
     */
    fun limits(
        resizeMode: Int,
        minResizeWidthDp: Int,
        minResizeHeightDp: Int,
        maxResizeWidthDp: Int,
        maxResizeHeightDp: Int,
        cellWidthDp: Float,
        cellHeightDp: Float,
        gapDp: Float,
        columns: Int,
        rows: Int,
        currentSpanX: Int,
        currentSpanY: Int,
    ): Limits {
        val horizontal = resizeMode and 1 != 0
        val vertical = resizeMode and 2 != 0
        fun cellsFor(dp: Int, cell: Float): Int {
            if (dp <= 0 || cell <= 0f) return 1
            return ceil((dp + gapDp) / (cell + gapDp) - 0.01f).toInt().coerceAtLeast(1)
        }
        fun maxCellsFor(dp: Int, cell: Float, cap: Int): Int {
            if (dp <= 0 || cell <= 0f) return cap
            return floor((dp + gapDp) / (cell + gapDp) + 0.01f).toInt().coerceIn(1, cap)
        }
        val gridMaxX = columns.coerceAtLeast(1)
        val gridMaxY = rows.coerceIn(1, WidgetEdit.MAX_SPAN_Y)
        if (!horizontal && !vertical) {
            return Limits(currentSpanX, currentSpanY, currentSpanX, currentSpanY, false, false)
        }
        val minX = if (horizontal) cellsFor(minResizeWidthDp, cellWidthDp).coerceAtMost(gridMaxX) else currentSpanX
        val minY = if (vertical) cellsFor(minResizeHeightDp, cellHeightDp).coerceAtMost(gridMaxY) else currentSpanY
        val maxX = if (horizontal) maxCellsFor(maxResizeWidthDp, cellWidthDp, gridMaxX).coerceAtLeast(minX) else currentSpanX
        val maxY = if (vertical) maxCellsFor(maxResizeHeightDp, cellHeightDp, gridMaxY).coerceAtLeast(minY) else currentSpanY
        return Limits(minX, minY, maxX, maxY, horizontal, vertical)
    }

    /**
     * The rectangle while dragging [handle] by [dxCells] columns and [dyCells] rows from [start].
     * The opposite edge stays put. The size stays within [limits] and the grid, and never crosses
     * another item on the page ([laid]).
     */
    fun resizeByHandle(
        laid: List<WorkspaceItem>,
        itemId: String,
        start: Rect,
        handle: Handle,
        dxCells: Int,
        dyCells: Int,
        limits: Limits,
        columns: Int,
        rows: Int,
    ): Rect {
        val left = handle == Handle.LEFT || handle == Handle.TOP_LEFT || handle == Handle.BOTTOM_LEFT
        val right = handle == Handle.RIGHT || handle == Handle.TOP_RIGHT || handle == Handle.BOTTOM_RIGHT
        val top = handle == Handle.TOP || handle == Handle.TOP_LEFT || handle == Handle.TOP_RIGHT
        val bottom = handle == Handle.BOTTOM || handle == Handle.BOTTOM_LEFT || handle == Handle.BOTTOM_RIGHT
        var best = start
        // Try the full drag first, then step back one cell at a time until it fits.
        val stepsX = if (limits.horizontal) dxCells else 0
        val stepsY = if (limits.vertical) dyCells else 0
        fun shrink(v: Int): Int = if (v > 0) v - 1 else if (v < 0) v + 1 else 0
        var cx = stepsX
        var cy = stepsY
        while (true) {
            val candidate = candidate(start, left, right, top, bottom, cx, cy, limits, columns, rows)
            if (fits(laid, itemId, candidate, columns, rows) || candidate == start) {
                best = candidate
                break
            }
            if (cx == 0 && cy == 0) break
            // Step back the axis that moved further, so the handle follows the finger.
            if (cx != 0 && (cy == 0 || kotlin.math.abs(cx) >= kotlin.math.abs(cy))) cx = shrink(cx) else cy = shrink(cy)
        }
        return best
    }

    private fun candidate(
        start: Rect,
        left: Boolean,
        right: Boolean,
        top: Boolean,
        bottom: Boolean,
        dx: Int,
        dy: Int,
        limits: Limits,
        columns: Int,
        rows: Int,
    ): Rect {
        var x = start.x
        var sx = start.spanX
        var y = start.y
        var sy = start.spanY
        if (right) sx = (start.spanX + dx).coerceIn(limits.minSpanX, maxOf(limits.maxSpanX, limits.minSpanX))
        if (left) {
            val newX = (start.x + dx).coerceIn(0, start.right - limits.minSpanX)
            val width = start.right - newX
            if (width <= maxOf(limits.maxSpanX, limits.minSpanX)) {
                x = newX
                sx = width
            }
        }
        if (bottom) sy = (start.spanY + dy).coerceIn(limits.minSpanY, maxOf(limits.maxSpanY, limits.minSpanY))
        if (top) {
            val newY = (start.y + dy).coerceIn(0, start.bottom - limits.minSpanY)
            val height = start.bottom - newY
            if (height <= maxOf(limits.maxSpanY, limits.minSpanY)) {
                y = newY
                sy = height
            }
        }
        if (x + sx > columns) sx = columns - x
        if (y + sy > rows) sy = rows - y
        return Rect(x, y, sx.coerceAtLeast(1), sy.coerceAtLeast(1))
    }

    /** Whole cells a drag of [dragPx] covers; past half a cell counts as one. */
    fun cellsFor(dragPx: Float, cellPx: Float): Int = if (cellPx <= 0f) 0 else (dragPx / cellPx).roundToInt()

    /**
     * The cell to drop a dragged widget on: its top-left corner after moving by ([dxPx], [dyPx]),
     * snapped to the nearest cell and kept inside the grid.
     */
    fun dropCell(startX: Int, startY: Int, dxPx: Float, dyPx: Float, cellPxW: Float, cellPxH: Float, spanX: Int, spanY: Int, columns: Int, rows: Int): Pair<Int, Int> {
        val x = (startX + cellsFor(dxPx, cellPxW)).coerceIn(0, (columns - spanX).coerceAtLeast(0))
        val y = (startY + cellsFor(dyPx, cellPxH)).coerceIn(0, (rows - spanY).coerceAtLeast(0))
        return x to y
    }

    /**
     * Keeps positioned pages consistent after any layout change: on a page where some items have
     * fixed cells, every item without one (a newly pinned app, a restored item) gets a free cell,
     * and a page left with no fixed cells goes back to the flowing layout.
     */
    fun settle(items: List<WorkspaceItem>, columns: Int, rows: Int): List<WorkspaceItem> {
        val pages = items.map { it.page }.distinct()
        var out = items
        for (page in pages) {
            val on = out.filter { it.page == page }
            val fixed = on.count { it.placed }
            if (fixed == 0 || fixed == on.size) continue
            out = fillUnplaced(out, page, columns, rows)
        }
        return out
    }

    private fun fillUnplaced(items: List<WorkspaceItem>, page: Int, columns: Int, rows: Int): List<WorkspaceItem> {
        val on = items.filter { it.page == page }
        val taken = on.filter { it.placed }.map { rectOf(it, columns) }.toMutableList()
        val cols = columns.coerceAtLeast(1)
        val assigned = HashMap<String, Pair<Int, Int>>()
        for (item in on.filterNot { it.placed }) {
            val sx = spanXOf(item, cols)
            val sy = spanYOf(item)
            var found: Pair<Int, Int>? = null
            var y = 0
            while (found == null && y < 64) {
                for (x in 0..(cols - sx).coerceAtLeast(0)) {
                    val r = Rect(x, y, sx, sy)
                    if (x + sx <= cols && taken.none { it.overlaps(r) }) {
                        found = x to y
                        break
                    }
                }
                y++
            }
            val cell = found ?: (0 to y)
            taken += Rect(cell.first, cell.second, sx, sy)
            assigned[item.itemId()] = cell
        }
        return items.map { item ->
            if (item.page != page || item.placed) item
            else assigned[item.itemId()]?.let { item.copy(x = it.first, y = it.second, placed = true) } ?: item
        }
    }

    /**
     * Menu moves (Move left / right) on a positioned page swap the two items' cells when both fit in
     * each other's place; otherwise the page goes back to list order.
     */
    fun afterReorder(before: List<WorkspaceItem>, after: List<WorkspaceItem>, itemId: String, columns: Int): List<WorkspaceItem> {
        val item = before.firstOrNull { it.itemId() == itemId } ?: return after
        val page = item.page
        if (!isPositioned(before, page)) return after
        if (after.map { it.itemId() } == before.map { it.itemId() }) return after
        // Find the item it swapped with: the one whose list index changed with it on the same page.
        val beforeIds = before.filter { it.page == page }.map { it.itemId() }
        val afterIds = after.filter { it.page == page }.map { it.itemId() }
        if (beforeIds.size != afterIds.size) return unplace(after, page)
        val i = beforeIds.indexOf(itemId)
        val j = afterIds.indexOf(itemId)
        if (i < 0 || j < 0 || i == j) return after
        val otherId = beforeIds[j]
        val a = before.first { it.itemId() == itemId }
        val b = before.first { it.itemId() == otherId }
        val laid = before.filter { it.page == page }
        val ra = Rect(b.x, b.y, spanXOf(a, columns), spanYOf(a))
        val rb = Rect(a.x, a.y, spanXOf(b, columns), spanYOf(b))
        val others = laid.filter { it.itemId() != itemId && it.itemId() != otherId }
        val ok = ra.right <= columns && rb.right <= columns && !ra.overlaps(rb) &&
            others.none { rectOf(it, columns).overlaps(ra) || rectOf(it, columns).overlaps(rb) }
        if (!ok) return unplace(after, page)
        return after.map {
            when (it.itemId()) {
                itemId -> it.copy(x = b.x, y = b.y, placed = true)
                otherId -> it.copy(x = a.x, y = a.y, placed = true)
                else -> it
            }
        }
    }

    private fun unplace(items: List<WorkspaceItem>, page: Int): List<WorkspaceItem> =
        items.map { if (it.page == page) it.copy(placed = false) else it }
}
