package com.victorious.launch.core.battery

/**
 * Low battery alert: the rules for when to post the alert and when to arm it again.
 *
 * The user picks a level from [MIN_PCT] to [MAX_PCT]. The alert fires once per discharge:
 * the first reading at or below the level while not charging posts it and disarms it. Plugging
 * in, or the level climbing [REARM_MARGIN] points above the pick, arms it again. The margin
 * stops a battery that wobbles by one point around the pick from alerting twice, and still
 * re-arms after a charge that happened while VictorLaunch was not running to see the plug-in.
 *
 * Victorious Framework
 */
object BatteryAlert {
    const val MIN_PCT = 2
    const val MAX_PCT = 14
    const val DEFAULT_PCT = 5
    const val REARM_MARGIN = 3

    /** Every level the setting offers, lowest first. */
    val LEVELS: List<Int> = (MIN_PCT..MAX_PCT).toList()

    fun clamp(pct: Int): Int = pct.coerceIn(MIN_PCT, MAX_PCT)

    /** Battery percent from the raw level and scale of ACTION_BATTERY_CHANGED, or null if unknown. */
    fun percent(level: Int, scale: Int): Int? {
        if (level < 0 || scale <= 0) return null
        return ((level * 100L) / scale).toInt().coerceIn(0, 100)
    }

    /**
     * What to do with one battery reading.
     *
     * [notify] posts the alert, [armed] is the state to store afterwards, and [clear] takes a
     * posted alert away because the phone is charging now.
     */
    data class Decision(val notify: Boolean, val armed: Boolean, val clear: Boolean)

    fun decide(enabled: Boolean, thresholdPct: Int, armed: Boolean, levelPct: Int?, charging: Boolean): Decision {
        if (!enabled) return Decision(notify = false, armed = true, clear = true)
        if (charging) return Decision(notify = false, armed = true, clear = true)
        if (levelPct == null) return Decision(notify = false, armed = armed, clear = false)
        val threshold = clamp(thresholdPct)
        if (levelPct <= threshold) {
            return Decision(notify = armed, armed = false, clear = false)
        }
        if (levelPct >= threshold + REARM_MARGIN) return Decision(notify = false, armed = true, clear = false)
        return Decision(notify = false, armed = armed, clear = false)
    }

    fun title(levelPct: Int): String = "Battery at $levelPct%"

    fun body(thresholdPct: Int): String =
        "Your phone reached the ${clamp(thresholdPct)}% low battery level you set. Plug it in soon."
}
