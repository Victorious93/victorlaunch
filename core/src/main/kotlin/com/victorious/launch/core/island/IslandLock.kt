package com.victorious.launch.core.island

/**
 * Island's own lock (Victorious, 24 Dec 2026): a lock for the work profile that is separate from the phone's lock, and
 * an optional wipe of Island after too many wrong tries at it. Both are Android's own work-profile features; VictorLaunch,
 * as Island's profile owner, only opens the setup screen and sets the limit. Off by default.
 */
object IslandLock {
    const val MIN_TRIES = 4
    const val MAX_TRIES = 30

    /** The choices VictorLaunch offers; 0 is off. */
    val CHOICES: List<Int> = listOf(0, 5, 10, 15, 20)

    fun isValidTries(n: Int): Boolean = n == 0 || n in MIN_TRIES..MAX_TRIES

    /** What the owner reads before confirming a limit. */
    fun describe(tries: Int): String =
        if (tries == 0) {
            "Island won't be erased for wrong tries."
        } else {
            "After $tries wrong tries in a row at Island's lock, Android erases Island and every app and file in it. " +
                "Your personal apps and VictorLaunch stay. If Island shares the phone's lock, wrong tries at the phone's lock count."
        }
}
