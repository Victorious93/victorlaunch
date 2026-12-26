package com.victorious.launch.core.launcher

/**
 * Safe startup after repeated failures. A Home start is "pending" from the moment Home begins to
 * load until it has drawn cleanly. If the process dies first (a crash while loading Home), the next
 * start sees the pending flag and counts one failure. [THRESHOLD] failures in a row, each within
 * [WINDOW_MS] of the one before, turn Safe Mode on: Personal Space, no optional panels.
 * A clean draw resets the count but leaves Safe Mode on until you leave it.
 */
object SafeStartup {
    const val THRESHOLD = 3
    const val WINDOW_MS = 10 * 60 * 1000L

    data class State(
        val pending: Boolean = false,
        val failures: Int = 0,
        val lastFailureAtMs: Long = 0L,
        val safeMode: Boolean = false,
    )

    /** Called when Home starts loading. */
    fun onHomeStart(state: State, nowMs: Long): State {
        var failures = state.failures
        var last = state.lastFailureAtMs
        if (state.pending) {
            val inWindow = last == 0L || (nowMs >= last && nowMs - last <= WINDOW_MS)
            failures = if (inWindow) failures + 1 else 1
            last = nowMs
        }
        return state.copy(
            pending = true,
            failures = failures,
            lastFailureAtMs = last,
            safeMode = state.safeMode || failures >= THRESHOLD,
        )
    }

    /** Called when an uncaught crash happens while Home is still loading. Counts it once. */
    fun onCrashDuringStart(state: State, nowMs: Long): State {
        if (!state.pending) return state
        val counted = onHomeStart(state.copy(pending = true), nowMs)
        // The crash is recorded; the next start must not count the same failure again.
        return counted.copy(pending = false)
    }

    /** Called once Home has drawn cleanly. */
    fun onHomeDrawn(state: State): State = state.copy(pending = false, failures = 0, lastFailureAtMs = 0L)

    /** You chose to leave Safe Mode. */
    fun exitSafeMode(state: State): State = state.copy(safeMode = false, pending = false, failures = 0, lastFailureAtMs = 0L)
}
