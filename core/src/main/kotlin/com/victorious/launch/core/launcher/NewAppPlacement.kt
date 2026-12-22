package com.victorious.launch.core.launcher

/**
 * "Add new apps to home" (Pixel Launcher, Lawnchair). Decides which freshly installed apps get an
 * icon on home. Pure: the app layer passes first-install times and what is already placed.
 *
 * A watermark (the newest install time already handled) keeps it from adding the same app
 * twice, or adding every old app when the switch is first turned on.
 */
object NewAppPlacement {
    /** At most this many icons per pass, so restoring a phone doesn't fill page after page. */
    const val MAX_PER_PASS = 10

    data class Plan(val toPin: List<String>, val watermarkMs: Long)

    /**
     * @param installs package to first-install time, for launchable personal apps.
     * @param watermarkMs newest install time already handled; 0 means "never set", which only
     *   sets the watermark and adds nothing.
     * @param placed packages already on home or in the dock, including inside folders.
     * @param hidden packages hidden from the drawer; never added.
     */
    fun plan(
        installs: List<Pair<String, Long>>,
        watermarkMs: Long,
        placed: Set<String>,
        hidden: Set<String>,
        max: Int = MAX_PER_PASS,
    ): Plan {
        val newest = maxOf(watermarkMs, installs.maxOfOrNull { it.second } ?: 0L)
        if (watermarkMs <= 0L) return Plan(emptyList(), newest)
        val fresh =
            installs
                .filter { (pkg, at) -> at > watermarkMs && pkg !in placed && pkg !in hidden }
                .sortedBy { it.second }
                .map { it.first }
                .distinct()
                .take(max.coerceAtLeast(0))
        return Plan(fresh, newest)
    }
}
