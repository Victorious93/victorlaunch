package com.victorious.launch.core.launcher

/**
 * Editing the dock's app list from the dock itself. The stored list can hold packages the dock
 * doesn't show (hidden or uninstalled apps), so moves step over those to the next shown app.
 */
object DockEdit {
    fun remove(dock: List<String>, pkg: String): List<String> = dock.filterNot { it == pkg }

    /**
     * Moves [pkg] one place left ([delta] < 0) or right ([delta] > 0) among the apps in [shown],
     * swapping it with that neighbour. Nothing changes at either end or if [pkg] isn't shown.
     */
    fun move(dock: List<String>, pkg: String, delta: Int, shown: Set<String>): List<String> {
        if (delta == 0 || pkg !in shown) return dock
        val from = dock.indexOf(pkg)
        if (from < 0) return dock
        val step = if (delta < 0) -1 else 1
        var to = from + step
        while (to in dock.indices && dock[to] !in shown) to += step
        if (to !in dock.indices) return dock
        val out = dock.toMutableList()
        out[from] = dock[to]
        out[to] = pkg
        return out
    }

    /** Result of [pin]: the new dock list and the shown app that had to make room, if any. */
    data class Pinned(val dock: List<String>, val movedOut: String?)

    /**
     * Pins [pkg] at the end of the dock. When that goes past [capacity], entries the dock doesn't
     * show (hidden or uninstalled apps) make room first, oldest first; only then does the oldest
     * shown app leave, and [Pinned.movedOut] names it so the user can be told. Already pinned:
     * nothing changes.
     */
    fun pin(dock: List<String>, pkg: String, capacity: Int, shown: Set<String>): Pinned {
        if (pkg in dock) return Pinned(dock, null)
        val next = (dock + pkg).toMutableList()
        var movedOut: String? = null
        while (next.size > capacity.coerceAtLeast(1)) {
            val stale = next.indexOfFirst { it != pkg && it !in shown }
            if (stale >= 0) {
                next.removeAt(stale)
            } else {
                val gone = next.removeAt(0)
                if (gone != pkg && movedOut == null) movedOut = gone
            }
        }
        return Pinned(next, movedOut)
    }

    /**
     * Puts [pkg] back at [index] after Remove (Undo). Nothing changes if it is already back or
     * the dock has since filled to [capacity], so Undo never pushes another app out.
     */
    fun restore(dock: List<String>, pkg: String, index: Int, capacity: Int): List<String> {
        if (pkg in dock || dock.size >= capacity.coerceAtLeast(1)) return dock
        val at = index.coerceIn(0, dock.size)
        return dock.subList(0, at) + pkg + dock.subList(at, dock.size)
    }

    /** Whether [pkg] can move one place in that direction (for showing the menu item). */
    fun canMove(dock: List<String>, pkg: String, delta: Int, shown: Set<String>): Boolean =
        move(dock, pkg, delta, shown) != dock
}
