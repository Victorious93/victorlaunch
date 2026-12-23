package com.victorious.launch.core.theme

/**
 * Dark theme on a schedule (Nova-style): off, follow the phone's dark theme, or between two times.
 * Times only; no location or sunset lookups. During the night window [nightMode] replaces the
 * mode picked in Settings; outside it, the picked mode stays.
 */
data class ThemeSchedule(
    val kind: Kind = Kind.OFF,
    val nightMode: FleetThemeMode = FleetThemeMode.DARK,
    /** Minutes after midnight when the night theme starts. */
    val startMin: Int = 22 * 60,
    /** Minutes after midnight when the night theme ends. */
    val endMin: Int = 7 * 60,
) {
    enum class Kind(val label: String) {
        OFF("Off"),
        FOLLOW_SYSTEM("Follow the phone"),
        TIMES("Between two times"),
    }

    fun clamped(): ThemeSchedule =
        copy(
            nightMode = if (nightMode in NIGHT_MODES) nightMode else FleetThemeMode.DARK,
            startMin = startMin.mod(DAY_MIN),
            endMin = endMin.mod(DAY_MIN),
        )

    /** Whether the night theme applies at [nowMin] minutes after midnight. Equal times mean never. */
    fun isNight(nowMin: Int, systemNight: Boolean): Boolean {
        val c = clamped()
        val now = nowMin.mod(DAY_MIN)
        return when (c.kind) {
            Kind.OFF -> false
            Kind.FOLLOW_SYSTEM -> systemNight
            Kind.TIMES ->
                when {
                    c.startMin == c.endMin -> false
                    c.startMin < c.endMin -> now >= c.startMin && now < c.endMin
                    else -> now >= c.startMin || now < c.endMin
                }
        }
    }

    /** The theme to show: [nightMode] in the night window, otherwise the mode picked in Settings. */
    fun effective(picked: FleetThemeMode, nowMin: Int, systemNight: Boolean): FleetThemeMode =
        if (isNight(nowMin, systemNight)) clamped().nightMode else picked

    fun encode(): String {
        val c = clamped()
        return "kind=${c.kind.name};night=${c.nightMode.name};start=${c.startMin};end=${c.endMin}"
    }

    companion object {
        const val DAY_MIN = 24 * 60

        /** Night themes offered: the dark palettes. */
        val NIGHT_MODES = listOf(FleetThemeMode.DARK, FleetThemeMode.NEON_FLEET, FleetThemeMode.NEON_RING)

        /** Tolerant: unknown keys and bad values fall back to defaults. */
        fun decode(text: String?): ThemeSchedule {
            val d = ThemeSchedule()
            if (text.isNullOrBlank()) return d
            val m =
                text.split(';').mapNotNull { kv ->
                    val i = kv.indexOf('=')
                    if (i <= 0) null else kv.substring(0, i).trim() to kv.substring(i + 1).trim()
                }.toMap()
            return ThemeSchedule(
                kind = Kind.entries.firstOrNull { it.name == m["kind"] } ?: d.kind,
                nightMode = NIGHT_MODES.firstOrNull { it.name == m["night"] } ?: d.nightMode,
                startMin = m["start"]?.toIntOrNull() ?: d.startMin,
                endMin = m["end"]?.toIntOrNull() ?: d.endMin,
            ).clamped()
        }

        /** "22:00" style, 24-hour; the UI may show it in the phone's own format. */
        fun hhmm(min: Int): String = "%02d:%02d".format(min.mod(DAY_MIN) / 60, min.mod(DAY_MIN) % 60)
    }
}
