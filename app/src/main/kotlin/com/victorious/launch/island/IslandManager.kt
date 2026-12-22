package com.victorious.launch.island

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.core.island.IslandCommand
import com.victorious.launch.core.island.IslandCommands
import com.victorious.launch.core.island.IslandPolicy
import com.victorious.launch.shizuku.PrivilegedResult

class IslandManager(private val context: Context) {
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    fun workProfile(): UserHandle? {
        val mine = android.os.Process.myUserHandle()
        return userManager.userProfiles.firstOrNull { it != mine }
    }

    fun hasWorkProfile(): Boolean = workProfile() != null

    fun isProfileOwner(): Boolean = dpm.isProfileOwnerApp(context.packageName)

    fun provisionIntent(): Intent =
        Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE).apply {
            putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
                IslandAdminReceiver.component(context),
            )
            putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true)
        }

    fun pauseWorkProfile(): Boolean {
        val user = workProfile() ?: return false
        val viaShizuku = tryShizukuQuiet(user, true)
        if (viaShizuku) return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            userManager.requestQuietModeEnabled(true, user)
        } else {
            false
        }
    }

    fun resumeWorkProfile(): Boolean {
        val user = workProfile() ?: return false
        val viaShizuku = tryShizukuQuiet(user, false)
        if (viaShizuku) return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            userManager.requestQuietModeEnabled(false, user)
        } else {
            false
        }
    }

    private fun tryShizukuQuiet(user: UserHandle, quiet: Boolean): Boolean {
        val ops =
            try {
                VictorLaunchApp.instance.privileged
            } catch (_: Exception) {
                return false
            }
        return ops.quietMode(userIdOf(user), quiet).ok
    }

    fun isQuietMode(): Boolean {
        val user = workProfile() ?: return false
        return userManager.isQuietModeEnabled(user)
    }

    /** Clones [packageName] into the work profile. False when the package id is malformed. */
    fun clone(packageName: String): Boolean = send(IslandCommands.forPackage(IslandCommands.CMD_CLONE, packageName))

    /** Freezes or unfreezes [packageName] in the work profile. False when the id is malformed. */
    fun freeze(packageName: String, frozen: Boolean): Boolean = send(IslandCommands.freeze(packageName, frozen))

    private fun send(command: IslandCommand?): Boolean {
        if (command == null) return false
        sendCommand(command)
        return true
    }

    /**
     * Runs [command] through Shizuku when it can, directly when this copy is the profile owner,
     * and otherwise sends it across profiles to VictorLaunch's own work-profile copy.
     */
    fun sendCommand(command: IslandCommand) {
        if (command is IslandCommand.ForPackage && tryShizuku(command).ok) return
        if (isProfileOwner()) {
            IslandCommandReceiver.run(dpm, IslandAdminReceiver.component(context), command)
            return
        }
        val intent =
            Intent(IslandCommands.ACTION).apply {
                setPackage(context.packageName)
                addCategory(Intent.CATEGORY_DEFAULT)
                IslandCommands.extras(command).forEach { (key, value) ->
                    when (value) {
                        is String -> putExtra(key, value)
                        is Boolean -> putExtra(key, value)
                        else -> Unit
                    }
                }
            }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.sendBroadcast(intent)
        }
    }

    fun tryShizuku(command: IslandCommand.ForPackage): PrivilegedResult {
        val ops =
            try {
                VictorLaunchApp.instance.privileged
            } catch (_: Exception) {
                return PrivilegedResult(false, "Shizuku not initialised")
            }
        val user = workProfile()?.let { userIdOf(it) } ?: 0
        val pkg = command.packageName
        return when (command) {
            is IslandCommand.Clone -> ops.installExisting(pkg, user)
            is IslandCommand.Freeze -> ops.freeze(pkg, true, user)
            is IslandCommand.Unfreeze -> ops.freeze(pkg, false, user)
            is IslandCommand.Hide -> ops.hide(pkg, true, user)
            is IslandCommand.Unhide -> ops.hide(pkg, false, user)
        }
    }

    fun setOfflineMode(enabled: Boolean, packages: List<String> = emptyList()): String {
        val shizukuHits =
            packages.count { pkg ->
                IslandCommands.freeze(pkg, enabled)?.let { tryShizuku(it).ok } ?: false
            }
        sendCommand(IslandCommand.Offline(enabled))
        val quiet = if (enabled) pauseWorkProfile() else resumeWorkProfile()
        val usedShizuku = shizukuHits > 0
        val path = IslandPolicy.describeOffline(nonRoot = !usedShizuku)
        return when {
            usedShizuku && quiet ->
                "Offline mode ${if (enabled) "on" else "off"} (Shizuku freeze + quiet). $path"
            isProfileOwner() || quiet ->
                "Offline mode ${if (enabled) "on" else "off"} (DPM restrictions + quiet). $path"
            else ->
                "Could not fully apply offline mode. Become profile owner or enable Shizuku. $path"
        }
    }

    fun lockdown(packages: List<String>, enabled: Boolean, confirmed: Boolean): String {
        if (!IslandPolicy.canLockdown(confirmed)) {
            return "Lockdown needs an explicit confirm. Nothing was changed."
        }
        packages.forEach { pkg -> freeze(pkg, frozen = enabled) }
        if (enabled) pauseWorkProfile() else resumeWorkProfile()
        return if (enabled) {
            "Island lockdown: froze ${packages.size} app(s) and paused the profile."
        } else {
            "Island lockdown off: unfroze ${packages.size} app(s) and resumed the profile."
        }
    }

    fun wipeProfile(confirmed: Boolean): String {
        val wipe =
            IslandCommands.wipe(confirmed)
                ?: return "Wipe refused — confirm is required. The work profile was not touched."
        if (isProfileOwner()) {
            IslandCommandReceiver.run(dpm, IslandAdminReceiver.component(context), wipe)
            return "Work profile wipe requested."
        }
        sendCommand(wipe)
        return "Wipe requested of the work-profile owner copy. Confirm already given in this UI."
    }
}
