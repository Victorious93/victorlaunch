package com.victorious.launch.core.island

/**
 * Rules for the Island firewall: a VPN that runs only inside Island and takes in just the Island apps the owner picked,
 * then drops their traffic, so those apps can't reach the internet. Apps not picked never enter it. Nothing is
 * forwarded, logged or inspected.
 *
 * Android's VPN builder treats an empty allowed-apps list as "every app", so an empty pick must never start the VPN.
 */
object IslandFirewall {
    const val MAX_APPS = 200

    /** The packages to block: valid names only, never VictorLaunch itself, sorted and capped. */
    fun clean(
        picked: Collection<String>,
        self: String,
    ): List<String> = picked.map { it.trim() }.filter { IslandCommands.isPackageName(it) && it != self }.distinct().sorted().take(MAX_APPS)

    /** Why the VPN must not start with [blocked], or null when it may. */
    fun startProblem(blocked: List<String>): String? =
        when {
            blocked.isEmpty() -> "Pick at least one Island app to block. With none picked, the firewall would block every Island app."
            else -> null
        }

    fun describe(
        blocked: Int,
        running: Boolean,
    ): String =
        when {
            !running -> "Island firewall is off. No Island app is blocked."
            blocked == 1 -> "Island firewall is on and blocks 1 Island app from the internet."
            else -> "Island firewall is on and blocks $blocked Island apps from the internet."
        }
}
