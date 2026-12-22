package com.victorious.launch.core.island

/**
 * One Island command, sent from VictorLaunch in the personal profile to its own copy in the
 * work profile (or run directly when this copy is the profile owner).
 *
 * Pure Kotlin so the wire format and its validation can be unit-tested. `:app` turns a
 * command into intent extras with [IslandCommands.extras] and back with [IslandCommands.parse],
 * then runs it with `DevicePolicyManager`.
 */
sealed interface IslandCommand {
    /** Wire name sent in [IslandCommands.EXTRA_CMD]. */
    val wire: String

    /** A command that acts on one installed package. */
    sealed interface ForPackage : IslandCommand {
        val packageName: String
    }

    data class Clone(override val packageName: String) : ForPackage {
        override val wire get() = IslandCommands.CMD_CLONE
    }

    data class Freeze(override val packageName: String) : ForPackage {
        override val wire get() = IslandCommands.CMD_FREEZE
    }

    data class Unfreeze(override val packageName: String) : ForPackage {
        override val wire get() = IslandCommands.CMD_UNFREEZE
    }

    data class Hide(override val packageName: String) : ForPackage {
        override val wire get() = IslandCommands.CMD_HIDE
    }

    data class Unhide(override val packageName: String) : ForPackage {
        override val wire get() = IslandCommands.CMD_UNHIDE
    }

    /** Adds or clears [IslandPolicy.OFFLINE_RESTRICTIONS] in the work profile. */
    data class Offline(val enabled: Boolean) : IslandCommand {
        override val wire get() = IslandCommands.CMD_OFFLINE
    }

    /**
     * Erases the work profile. Only exists once the UI has had an explicit confirm; [parse]
     * refuses a wipe without [IslandCommands.EXTRA_CONFIRMED].
     */
    data object Wipe : IslandCommand {
        override val wire get() = IslandCommands.CMD_WIPE
    }
}

object IslandCommands {
    const val ACTION = "com.victorious.launch.action.ISLAND_CMD"
    const val EXTRA_CMD = "cmd"
    const val EXTRA_PACKAGE = "package"
    const val EXTRA_ENABLED = "enabled"
    const val EXTRA_CONFIRMED = "confirmed"

    const val CMD_CLONE = "clone"
    const val CMD_FREEZE = "freeze"
    const val CMD_UNFREEZE = "unfreeze"
    const val CMD_HIDE = "hide"
    const val CMD_UNHIDE = "unhide"
    const val CMD_OFFLINE = "offline"
    const val CMD_WIPE = "wipe"

    /**
     * Android application id: two or more dot-separated segments, each starting with a letter
     * and holding only letters, digits and underscores. Longer than any real id is refused too.
     */
    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
    private const val MAX_PACKAGE_LENGTH = 255

    fun isValidPackage(packageName: String?): Boolean =
        packageName != null && packageName.length <= MAX_PACKAGE_LENGTH && PACKAGE.matches(packageName)

    /** Builds a package command, or null when [packageName] is not a valid application id. */
    fun forPackage(wire: String, packageName: String): IslandCommand.ForPackage? {
        if (!isValidPackage(packageName)) return null
        return when (wire) {
            CMD_CLONE -> IslandCommand.Clone(packageName)
            CMD_FREEZE -> IslandCommand.Freeze(packageName)
            CMD_UNFREEZE -> IslandCommand.Unfreeze(packageName)
            CMD_HIDE -> IslandCommand.Hide(packageName)
            CMD_UNHIDE -> IslandCommand.Unhide(packageName)
            else -> null
        }
    }

    /** Freeze or unfreeze, the pair lockdown and the app lists toggle between. */
    fun freeze(packageName: String, frozen: Boolean): IslandCommand.ForPackage? =
        forPackage(if (frozen) CMD_FREEZE else CMD_UNFREEZE, packageName)

    /**
     * Wipe is only built behind [IslandPolicy.canWipe]; without a confirm this returns null so
     * nothing can be sent.
     */
    fun wipe(confirmed: Boolean): IslandCommand.Wipe? = if (IslandPolicy.canWipe(confirmed)) IslandCommand.Wipe else null

    /**
     * Intent extras for [command]. Values are only String or Boolean so `:app` can copy them
     * with `putExtra` without casts.
     */
    fun extras(command: IslandCommand): Map<String, Any> =
        buildMap {
            put(EXTRA_CMD, command.wire)
            when (command) {
                is IslandCommand.ForPackage -> put(EXTRA_PACKAGE, command.packageName)
                is IslandCommand.Offline -> put(EXTRA_ENABLED, command.enabled)
                IslandCommand.Wipe -> put(EXTRA_CONFIRMED, true)
            }
        }

    /**
     * Reads a received command. Returns null for an unknown command, a missing or malformed
     * package, or a wipe that was not confirmed, so the receiver does nothing.
     */
    fun parse(
        cmd: String?,
        packageName: String?,
        enabled: Boolean,
        confirmed: Boolean,
    ): IslandCommand? =
        when (cmd) {
            null -> null
            CMD_OFFLINE -> IslandCommand.Offline(enabled)
            CMD_WIPE -> wipe(confirmed)
            else -> packageName?.let { forPackage(cmd, it) }
        }
}
