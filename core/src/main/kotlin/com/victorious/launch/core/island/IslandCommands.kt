package com.victorious.launch.core.island

/** The Island commands the personal profile sends to VictorLaunch's copy in the work profile. */
enum class IslandCommand(val wire: String, val needsPackage: Boolean) {
    CLONE("clone", true),
    FREEZE("freeze", true),
    UNFREEZE("unfreeze", true),
    HIDE("hide", true),
    UNHIDE("unhide", true),
    OFFLINE("offline", false),
    WIPE("wipe", false),

    /** Set one runtime permission's grant state for an Island app (DevicePolicyManager.setPermissionGrantState). */
    PERMISSION("permission", true),

    /** Open Android's screen for setting Island's own lock (the work challenge), separate from the phone's lock. */
    LOCK_SETUP("lock_setup", false),

    /** Erase Island after [IslandRequest.count] wrong tries at its lock (DevicePolicyManager.setMaximumFailedPasswordsForWipe); 0 turns it off. */
    WRONG_TRIES("wrong_tries", false),

    /** Open the Island vault (encrypted files, key kept in Island) and turn on its Save to Island vault share target. */
    VAULT("vault", false),

    /** Open the Island firewall screen inside Island, where the owner picks Island apps to cut off the internet. */
    FIREWALL("firewall", false),
    ;

    companion object {
        fun fromWire(wire: String?): IslandCommand? = entries.firstOrNull { it.wire == wire }

        fun freeze(frozen: Boolean): IslandCommand = if (frozen) FREEZE else UNFREEZE
    }
}

/** A parsed command, ready to run once [IslandCommands.check] has passed. */
data class IslandRequest(
    val command: IslandCommand,
    val packageName: String = "",
    val enabled: Boolean = false,
    val confirmed: Boolean = false,
    /** [IslandCommand.PERMISSION] only: a permission from [IslandPermissions.ALLOWED]. */
    val permission: String = "",
    /** [IslandCommand.PERMISSION] only: one of [IslandPermissions.STATES]. */
    val grantState: String = "",
    /** [IslandCommand.WRONG_TRIES] only: 0 for off, otherwise within [IslandLock.MIN_TRIES]..[IslandLock.MAX_TRIES]. */
    val count: Int = 0,
)

object IslandCommands {
    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    fun isPackageName(s: String): Boolean = s.length <= 255 && PACKAGE.matches(s)

    /** Builds a request from intent extras; null for an unknown command. */
    fun parse(
        wire: String?,
        packageName: String?,
        enabled: Boolean,
        confirmed: Boolean,
        permission: String? = null,
        grantState: String? = null,
        count: Int = 0,
    ): IslandRequest? {
        val cmd = IslandCommand.fromWire(wire) ?: return null
        return IslandRequest(cmd, packageName.orEmpty().trim(), enabled, confirmed, permission.orEmpty(), grantState.orEmpty(), count)
    }

    /** Why [r] must not run, or null when it may. A wipe always needs an explicit confirm. */
    fun check(r: IslandRequest): String? =
        when {
            r.command.needsPackage && !isPackageName(r.packageName) -> "invalid package name"
            r.command == IslandCommand.WIPE && !IslandPolicy.canWipe(r.confirmed) -> "wipe needs an explicit confirm"
            r.command == IslandCommand.PERMISSION && r.permission !in IslandPermissions.ALLOWED -> "not a runtime permission this can change"
            r.command == IslandCommand.PERMISSION && r.grantState !in IslandPermissions.STATES -> "state must be granted, denied or default"
            r.command == IslandCommand.WRONG_TRIES && !IslandLock.isValidTries(r.count) ->
                "wrong tries must be 0 (off) or ${IslandLock.MIN_TRIES} to ${IslandLock.MAX_TRIES}"
            r.command == IslandCommand.WRONG_TRIES && r.count > 0 && !r.confirmed -> "a wipe after wrong tries needs an explicit confirm"
            else -> null
        }
}
