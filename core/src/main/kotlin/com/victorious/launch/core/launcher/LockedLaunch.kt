package com.victorious.launch.core.launcher

/**
 * How a launch that didn't come from tapping an icon treats a locked app (Settings > Lockdown).
 * Home gestures, icon swipes and headset buttons can name an app; a locked app must still ask for
 * biometrics, and the prompt can only show while VictorLaunch is in front.
 */
enum class LockedLaunch {
    /** Not locked: open it. */
    OPEN,

    /** Locked and home is in front: ask for biometrics first. */
    ASK,

    /** Locked and another app is in front (a headset button): don't open it. */
    REFUSE,
    ;

    companion object {
        fun decide(locked: Boolean, homeInFront: Boolean): LockedLaunch =
            when {
                !locked -> OPEN
                homeInFront -> ASK
                else -> REFUSE
            }
    }
}
