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

    /** Whether [pkg] can move one place in that direction (for showing the menu item). */
    fun canMove(dock: List<String>, pkg: String, delta: Int, shown: Set<String>): Boolean =
        move(dock, pkg, delta, shown) != dock
}
