package com.victorious.launch.core.island

/**
 * Inactivity wipe for the Island work profile: if nobody unlocks the phone for [InactivityWipeSettings.timeoutMs],
 * VictorLaunch's profile-owner copy erases the work profile. Pure logic; `app/` stores the state, schedules the
 * alarms and runs the wipe. Victorious's split (24 Dec 2026): DroidCommand AI is the control panel (settings,
 * timer length, remote wipe, logs); VictorLaunch counts down and runs the erase, because only the app that owns
 * the work profile can erase it. See `docs/INACTIVITY_WIPE.md`.
 *
 * Off by default. Turning it on counts as an unlock, so the countdown always starts full.
 *
 * Time: an unlock is recorded both as wall-clock time and as time since boot ([UnlockMark]). Within one boot the
 * time since boot decides, so changing the phone's clock neither speeds the wipe up nor holds it off. After a
 * reboot only the wall clock is left, so a deadline that passed while the phone was off still wipes on the next
 * check. If the wall clock is behind the last unlock after a reboot, it is treated as no time having passed, so a
 * wrong clock can delay the wipe but never cause one.
 */
data class InactivityWipeSettings(
    val enabled: Boolean = false,
    val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    companion object {
        const val HOUR_MS: Long = 60L * 60L * 1000L
        const val DEFAULT_TIMEOUT_MS: Long = 72L * HOUR_MS
        const val MIN_TIMEOUT_MS: Long = 2L * HOUR_MS
        const val MAX_TIMEOUT_MS: Long = 30L * 24L * HOUR_MS
    }
}

/** When the phone was last unlocked: wall-clock time, time since boot, and which boot (Settings.Global.BOOT_COUNT). */
data class UnlockMark(val wallMs: Long, val elapsedMs: Long, val bootCount: Int)

/** The current time in the same three parts as [UnlockMark]. */
data class WipeClock(val wallMs: Long, val elapsedMs: Long, val bootCount: Int)

sealed class WipeDecision {
    /** The feature is off, or there is no unlock on record yet. Nothing is scheduled. */
    data object Off : WipeDecision()

    /**
     * Not yet. [warning] is a warning threshold (24 h or 1 h before the wipe) that is due now and not yet shown,
     * or null. Check again after [checkAgainInMs].
     */
    data class Wait(val remainingMs: Long, val warning: Long?, val checkAgainInMs: Long) : WipeDecision()

    /** The deadline has passed with no unlock: erase the work profile now. */
    data object WipeNow : WipeDecision()
}

object InactivityWipe {
    /** Warnings before the wipe, largest first. Thresholds longer than the timeout are skipped. */
    val WARNINGS_MS: List<Long> = listOf(24L * InactivityWipeSettings.HOUR_MS, InactivityWipeSettings.HOUR_MS)

    /** Time left before the wipe, never below zero. */
    fun remainingMs(settings: InactivityWipeSettings, last: UnlockMark, now: WipeClock): Long {
        val passed =
            if (now.bootCount == last.bootCount && now.elapsedMs >= last.elapsedMs) {
                now.elapsedMs - last.elapsedMs
            } else {
                // Another boot (or a time-since-boot that went backwards, which only a reboot does): the wall clock is
                // all that is left. A clock behind the last unlock counts as no time passed.
                (now.wallMs - last.wallMs).coerceAtLeast(0L)
            }
        return (settings.timeoutMs - passed).coerceAtLeast(0L)
    }

    /**
     * What to do now. [warned] holds the warning thresholds already shown since [last]; the caller clears it on every
     * unlock.
     */
    fun decide(settings: InactivityWipeSettings, last: UnlockMark?, now: WipeClock, warned: Set<Long> = emptySet()): WipeDecision {
        if (!settings.enabled || last == null) return WipeDecision.Off
        val remaining = remainingMs(settings, last, now)
        if (remaining <= 0L) return WipeDecision.WipeNow
        val thresholds = WARNINGS_MS.filter { it < settings.timeoutMs }
        val due = thresholds.filter { remaining <= it && it !in warned }.minOrNull()
        val nextThreshold = thresholds.filter { it < remaining }.maxOrNull()
        val checkAgain = if (nextThreshold == null) remaining else remaining - nextThreshold
        return WipeDecision.Wait(remaining, due, checkAgain.coerceAtLeast(1L))
    }

    /** Settings from DroidCommand's request: `enabled` and `timeout_hours`, or the reason they are refused. */
    fun parseSettings(enabled: Any?, timeoutHours: Any?): Result<InactivityWipeSettings> {
        if (enabled !is Boolean) return Result.failure(IllegalArgumentException("enabled must be true or false"))
        val hours =
            when (timeoutHours) {
                null -> InactivityWipeSettings.DEFAULT_TIMEOUT_MS / InactivityWipeSettings.HOUR_MS
                is Int -> timeoutHours.toLong()
                is Long -> timeoutHours
                else -> return Result.failure(IllegalArgumentException("timeout_hours must be a whole number"))
            }
        val ms = hours * InactivityWipeSettings.HOUR_MS
        if (ms < InactivityWipeSettings.MIN_TIMEOUT_MS || ms > InactivityWipeSettings.MAX_TIMEOUT_MS) {
            return Result.failure(IllegalArgumentException("timeout_hours must be between 2 and 720"))
        }
        return Result.success(InactivityWipeSettings(enabled, ms))
    }
}
