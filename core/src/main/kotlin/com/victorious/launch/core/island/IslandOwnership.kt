package com.victorious.launch.core.island

/**
 * Whose work profile this is. VictorLaunch manages (clone, freeze, hide, offline, lockdown, wipe,
 * permissions, its own lock) only a work profile that its own copy owns. A work profile made by
 * the Island app, Shelter, Insular or a company is left alone: VictorLaunch only shows and opens
 * its apps, and can pause or resume it on your tap like any home app.
 *
 * Victorious Framework
 */
enum class IslandOwner {
    /** VictorLaunch's copy is the profile owner. */
    VICTORLAUNCH,

    /** Another app owns it, or VictorLaunch isn't even installed in it. */
    OTHER,

    /** VictorLaunch is installed in it, but who owns it can't be read from here. */
    UNKNOWN,
}

object IslandOwnership {
    /**
     * Reads `dpm list-owners` output (Android 12+, run through Shizuku) for [userId]. Lines look like
     * `User 10: admin=com.example/.Admin,ProfileOwner`. Returns null when the output names no
     * owner for that user or can't be read.
     */
    fun fromDpmOwners(output: String, userId: Int, ourPackage: String): IslandOwner? {
        val line =
            output.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("User $userId:") && it.contains("admin=") }
                ?: return null
        val admin = line.substringAfter("admin=").substringBefore(',').substringBefore(' ').trim()
        val pkg = admin.substringBefore('/')
        if (pkg.isEmpty()) return null
        return if (pkg == ourPackage) IslandOwner.VICTORLAUNCH else IslandOwner.OTHER
    }

    /** Management that goes around Android's owner check (Shizuku `pm` commands) needs a proven owner. */
    fun mayUseShizuku(owner: IslandOwner): Boolean = owner == IslandOwner.VICTORLAUNCH

    /**
     * A command sent to VictorLaunch's copy in the profile is checked there again (only a profile
     * owner acts on it), so it may go when the owner is unknown, never when it is someone else.
     */
    fun maySendCommand(owner: IslandOwner): Boolean = owner != IslandOwner.OTHER

    const val LEAVE_ALONE = "This work profile wasn't made by VictorLaunch, so VictorLaunch leaves it alone. Manage it in the app that made it."
}
