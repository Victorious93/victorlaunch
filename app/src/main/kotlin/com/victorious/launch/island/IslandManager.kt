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
import com.victorious.launch.core.island.IslandOwner
import com.victorious.launch.core.island.IslandOwnership
import com.victorious.launch.core.island.IslandPolicy
import com.victorious.launch.core.island.IslandRequest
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

    /**
     * Who owns the work profile. VictorLaunch manages only one its own copy owns; one made by the
     * Island app, Shelter or a company is left alone (see [IslandOwnership]).
     */
    fun owner(): IslandOwner {
        if (isProfileOwner()) return IslandOwner.VICTORLAUNCH
        val user = workProfile() ?: return IslandOwner.OTHER
        val serial = runCatching { userManager.getSerialNumberForUser(user) }.getOrDefault(-1L)
        ownerCache[serial]?.let { return it }
        // VictorLaunch can't own a profile it isn't installed in.
        val installed =
            runCatching {
                context.getSystemService(android.content.pm.LauncherApps::class.java)
                    .getApplicationInfo(context.packageName, 0, user)
                true
            }.getOrDefault(false)
        if (!installed) return IslandOwner.OTHER.also { ownerCache[serial] = it }
        val fromShizuku =
            runCatching {
                val ops = VictorLaunchApp.instance.privileged
                if (!ops.isReady()) return@runCatching null
                val out = ops.exec(listOf("dpm", "list-owners"))
                if (!out.ok) null else IslandOwnership.fromDpmOwners(out.detail, userIdOf(user), context.packageName)
            }.getOrNull()
        if (fromShizuku != null) ownerCache[serial] = fromShizuku
        return fromShizuku ?: IslandOwner.UNKNOWN
    }

    /** False for a work profile VictorLaunch didn't make. Showing and opening its apps is always fine. */
    fun mayManage(): Boolean = IslandOwnership.maySendCommand(owner())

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

    /** Returns false, sending nothing, when the work profile isn't VictorLaunch's to manage. */
    fun sendCommand(
        cmd: String,
        packageName: String,
        extras: (Intent.() -> Unit)? = null,
    ): Boolean {
        val owner = owner()
        if (!IslandOwnership.maySendCommand(owner)) return false
        if (IslandOwnership.mayUseShizuku(owner) && tryShizuku(cmd, packageName).ok) return true
        val intent =
            Intent(IslandCommandReceiver.ACTION).apply {
                setPackage(context.packageName)
                putExtra(IslandCommandReceiver.EXTRA_CMD, cmd)
                putExtra(IslandCommandReceiver.EXTRA_PACKAGE, packageName)
                addCategory(Intent.CATEGORY_DEFAULT)
                extras?.invoke(this)
            }
        if (isProfileOwner()) {
            IslandCommandReceiver().onReceive(context, intent)
            return true
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.sendBroadcast(intent)
        }
        return true
    }

    fun tryShizuku(cmd: String, packageName: String): PrivilegedResult {
        val ops =
            try {
                VictorLaunchApp.instance.privileged
            } catch (_: Exception) {
                return PrivilegedResult(false, "Shizuku not initialised")
            }
        val user = workProfile()?.let { userIdOf(it) } ?: 0
        val request = IslandCommands.parse(cmd, packageName, enabled = false, confirmed = false)
            ?: return PrivilegedResult(false, "unknown cmd")
        IslandCommands.check(request)?.let { return PrivilegedResult(false, it) }
        return when (request.command) {
            IslandCommand.CLONE -> ops.installExisting(request.packageName, user)
            IslandCommand.FREEZE -> ops.freeze(request.packageName, true, user)
            IslandCommand.UNFREEZE -> ops.freeze(request.packageName, false, user)
            IslandCommand.HIDE -> ops.hide(request.packageName, true, user)
            IslandCommand.UNHIDE -> ops.hide(request.packageName, false, user)
            IslandCommand.OFFLINE, IslandCommand.WIPE, IslandCommand.PERMISSION,
            IslandCommand.LOCK_SETUP, IslandCommand.WRONG_TRIES, IslandCommand.VAULT, IslandCommand.FIREWALL,
            -> PrivilegedResult(false, "not a Shizuku command")
        }
    }

    fun setOfflineMode(enabled: Boolean, packages: List<String> = emptyList()): String {
        if (!mayManage()) return IslandOwnership.LEAVE_ALONE
        val shizukuHits =
            if (!IslandOwnership.mayUseShizuku(owner())) 0 else packages.count { pkg ->
                tryShizuku(
                    if (enabled) IslandCommandReceiver.CMD_FREEZE else IslandCommandReceiver.CMD_UNFREEZE,
                    pkg,
                ).ok
            }
        if (isProfileOwner()) {
            val admin = IslandAdminReceiver.component(context)
            IslandPolicy.OFFLINE_RESTRICTIONS.forEach { key ->
                if (enabled) dpm.addUserRestriction(admin, key) else dpm.clearUserRestriction(admin, key)
            }
        } else {
            sendCommand(IslandCommandReceiver.CMD_OFFLINE, "") {
                putExtra(IslandCommandReceiver.EXTRA_ENABLED, enabled)
            }
        }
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
        if (!mayManage()) return IslandOwnership.LEAVE_ALONE
        packages.forEach { pkg ->
            sendCommand(if (enabled) IslandCommandReceiver.CMD_FREEZE else IslandCommandReceiver.CMD_UNFREEZE, pkg)
        }
        if (enabled) pauseWorkProfile() else resumeWorkProfile()
        return if (enabled) {
            "Island lockdown: froze ${packages.size} app(s) and paused the profile."
        } else {
            "Island lockdown off: unfroze ${packages.size} app(s) and resumed the profile."
        }
    }

    /** Opens the Island vault in Island's copy, which also turns on Save to Island vault there. */
    fun openVault() = sendCommand(IslandCommandReceiver.CMD_VAULT, "")

    /** Opens the Island firewall screen inside Island. */
    fun openFirewall() = sendCommand(IslandCommandReceiver.CMD_FIREWALL, "")

    /** Opens Android's screen for Island's own lock, in Island. */
    fun openIslandLockSetup() = sendCommand(IslandCommandReceiver.CMD_LOCK_SETUP, "")

    /** Sets how many wrong tries at Island's lock erase Island; 0 turns it off. A limit above 0 needs [confirmed]. */
    fun setWrongTriesWipe(tries: Int, confirmed: Boolean): String {
        val request = IslandRequest(IslandCommand.WRONG_TRIES, count = tries, confirmed = confirmed)
        IslandCommands.check(request)?.let { return "Not changed: $it." }
        if (!mayManage()) return IslandOwnership.LEAVE_ALONE
        sendCommand(IslandCommandReceiver.CMD_WRONG_TRIES, "") {
            putExtra(IslandCommandReceiver.EXTRA_COUNT, tries)
            putExtra(IslandCommandReceiver.EXTRA_CONFIRMED, confirmed)
        }
        context.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_TRIES, tries).apply()
        return if (tries == 0) "Asked Island to stop wiping after wrong tries." else "Asked Island to erase itself after $tries wrong tries."
    }

    /** The limit last asked from here, or 0. Island itself holds the real setting. */
    fun askedWrongTries(): Int {
        val prefs = context.getSharedPreferences(LOCK_PREFS, Context.MODE_PRIVATE)
        if (!hasWorkProfile()) {
            // Island is gone, and its limit with it; a new Island starts with none.
            prefs.edit().remove(KEY_TRIES).apply()
            return 0
        }
        return prefs.getInt(KEY_TRIES, 0)
    }

    fun wipeProfile(confirmed: Boolean): String {
        if (!IslandPolicy.canWipe(confirmed)) {
            return "Wipe refused — confirm is required. The work profile was not touched."
        }
        if (isProfileOwner()) {
            dpm.wipeData(0)
            return "Work profile wipe requested."
        }
        if (!mayManage()) return IslandOwnership.LEAVE_ALONE
        sendCommand(IslandCommandReceiver.CMD_WIPE, "") {
            putExtra(IslandCommandReceiver.EXTRA_CONFIRMED, true)
        }
        return "Wipe requested of the work-profile owner copy. Confirm already given in this UI."
    }

    companion object {
        /** Who owns each work profile, by its serial, for this run of the app. */
        private val ownerCache = java.util.concurrent.ConcurrentHashMap<Long, IslandOwner>()

        private const val LOCK_PREFS = "island_lock"
        private const val KEY_TRIES = "wrong_tries_asked"
    }
}
