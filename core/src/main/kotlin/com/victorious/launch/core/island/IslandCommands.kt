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
    ): IslandRequest? {
        val cmd = IslandCommand.fromWire(wire) ?: return null
        return IslandRequest(cmd, packageName.orEmpty().trim(), enabled, confirmed, permission.orEmpty(), grantState.orEmpty())
    }

    /** Why [r] must not run, or null when it may. A wipe always needs an explicit confirm. */
    fun check(r: IslandRequest): String? =
        when {
            r.command.needsPackage && !isPackageName(r.packageName) -> "invalid package name"
            r.command == IslandCommand.WIPE && !IslandPolicy.canWipe(r.confirmed) -> "wipe needs an explicit confirm"
            r.command == IslandCommand.PERMISSION && r.permission !in IslandPermissions.ALLOWED -> "not a runtime permission this can change"
            r.command == IslandCommand.PERMISSION && r.grantState !in IslandPermissions.STATES -> "state must be granted, denied or default"
            else -> null
        }
}
