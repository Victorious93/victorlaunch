package com.victorious.launch.core.launcher

/**
 * Turns headset-button down/up times into double, triple and long presses. Pure, so it is
 * unit-tested without a phone. The caller schedules [onTimeout] at the deadline [onUp] returns.
 */
class HeadsetPressCounter(
    private val gapMs: Long = 400L,
    private val longPressMs: Long = 800L,
) {
    private var count = 0
    private var downAt = -1L
    private var lastUpAt = -1L

    fun onDown(nowMs: Long) {
        if (downAt >= 0) return // key repeat while held
        count = if (lastUpAt >= 0 && nowMs - lastUpAt <= gapMs) count + 1 else 1
        downAt = nowMs
    }

    /** Returns a long press right away, or null plus a deadline (in [deadline]) for the tap count. */
    fun onUp(nowMs: Long): Result {
        if (downAt < 0) return Result(null, null)
        val held = nowMs - downAt
        downAt = -1L
        if (held >= longPressMs) {
            reset()
            return Result(HomeGesture.HEADSET_LONG_PRESS, null)
        }
        lastUpAt = nowMs
        return Result(null, nowMs + gapMs)
    }

    /** Call at the deadline. Returns the press pattern once no further press came in time. */
    fun onTimeout(nowMs: Long): HomeGesture? {
        if (downAt >= 0 || lastUpAt < 0 || nowMs - lastUpAt < gapMs) return null
        val n = count
        reset()
        return when {
            n == 2 -> HomeGesture.HEADSET_DOUBLE_PRESS
            n >= 3 -> HomeGesture.HEADSET_TRIPLE_PRESS
            else -> null
        }
    }

    private fun reset() {
        count = 0
        downAt = -1L
        lastUpAt = -1L
    }

    data class Result(val gesture: HomeGesture?, val deadline: Long?)
}
