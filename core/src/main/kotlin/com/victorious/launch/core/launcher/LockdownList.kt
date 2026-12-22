package com.victorious.launch.core.launcher

/** One row of the Hide / Lock list. [missing] means the app no longer shows as launchable. */
data class LockdownRow(
    val packageName: String,
    val label: String,
    val hidden: Boolean,
    val locked: Boolean,
    val missing: Boolean = false,
)

/**
 * Builds the Settings → Lockdown list: every launchable app, plus hidden or locked packages that
 * are no longer launchable (for example disabled by an older build's system hide), so they can
 * always be brought back. Apps you hid or locked come first.
 */
object LockdownList {
    const val DEFAULT_LIMIT = 60

    fun rows(
        apps: List<SearchableApp>,
        hidden: Set<String>,
        locked: Set<String>,
        query: String,
        limit: Int = DEFAULT_LIMIT,
    ): List<LockdownRow> {
        val byPkg = apps.distinctBy { it.packageName }
        val known = byPkg.map { it.packageName }.toSet()
        val present =
            byPkg.map { LockdownRow(it.packageName, it.label, it.packageName in hidden, it.packageName in locked) }
        val gone =
            (hidden + locked).filter { it !in known }.sorted().map {
                LockdownRow(it, it, it in hidden, it in locked, missing = true)
            }
        val all = gone + present
        val q = query.trim()
        val matched =
            if (q.isEmpty()) {
                all
            } else {
                all.filter { r ->
                    AppSearch.score(SearchableApp(r.packageName, r.label), q) > 0
                }
            }
        return matched
            .sortedWith(
                compareByDescending<LockdownRow> { it.hidden || it.locked || it.missing }
                    .thenBy { it.label.lowercase() },
            )
            .take(limit)
    }

    fun toggle(set: Set<String>, pkg: String): Set<String> = if (pkg in set) set - pkg else set + pkg
}
