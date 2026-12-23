package com.victorious.launch.core.guest

/**
 * Guest mode: a launcher view that shows only the apps you allow, with Settings, editing, the
 * drawer's other apps and the fleet tray out of reach until you leave with fingerprint or PIN.
 * It is not a separate Android user: allowed apps keep their own data, and notifications still show.
 */
data class GuestMode(
    val enabled: Boolean = false,
    /** Allowed apps, in the order you picked them. */
    val allowed: List<String> = emptyList(),
) {
    fun allows(packageName: String): Boolean = enabled && packageName in allowed

    /** The apps a guest sees: only allowed ones, in the order they were allowed, hidden apps never. */
    fun <T> visible(apps: List<T>, hidden: Set<String>, packageOf: (T) -> String): List<T> {
        val byPkg = apps.groupBy(packageOf)
        return allowed.filterNot { it in hidden }.flatMap { byPkg[it].orEmpty().take(1) }
    }

    fun encode(): String = (if (enabled) "on" else "off") + "|" + allowed.joinToString(",")

    companion object {
        const val MAX_APPS = 60
        private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

        /** Tolerant: bad names are dropped, repeats kept once, the list capped at [MAX_APPS]. */
        fun decode(raw: String?): GuestMode {
            if (raw.isNullOrBlank()) return GuestMode()
            val bar = raw.indexOf('|')
            val on = (if (bar >= 0) raw.substring(0, bar) else raw).trim() == "on"
            val list =
                if (bar < 0) emptyList()
                else raw.substring(bar + 1).split(',').map { it.trim() }.filter { PACKAGE.matches(it) }.distinct().take(MAX_APPS)
            return GuestMode(on && list.isNotEmpty(), list)
        }

        /**
         * Why guest mode can't start now, or null when it can. A phone with no screen lock can't
         * keep a guest from leaving, and an empty list would leave the guest nothing to open.
         */
        fun startProblem(allowed: List<String>, hasScreenLock: Boolean): String? =
            when {
                !hasScreenLock -> "Set a screen lock (PIN, pattern or fingerprint) first, so only you can leave guest mode."
                allowed.isEmpty() -> "Pick at least one app for guests."
                else -> null
            }
    }
}
