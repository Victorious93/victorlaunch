package com.victorious.launch.core.launcher

/** The Security status widget's words, from what VictorLaunch already knows. Pure, so it is unit-tested. */
object SecurityStatus {
    data class Lines(val title: String, val line1: String, val line2: String, val good: Boolean)

    fun lines(screenLockSet: Boolean, islandSetUp: Boolean, lockedApps: Int): Lines {
        val apps = when (lockedApps) {
            0 -> "no apps locked"
            1 -> "1 app locked"
            else -> "$lockedApps apps locked"
        }
        return Lines(
            title = "Security status",
            line1 = if (screenLockSet) "Screen lock is on" else "No screen lock set",
            line2 = (if (islandSetUp) "Island set up" else "No Island") + " · " + apps,
            good = screenLockSet,
        )
    }
}
