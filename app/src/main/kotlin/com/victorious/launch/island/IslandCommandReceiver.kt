package com.victorious.launch.island

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.victorious.launch.island.firewall.IslandFirewallActivity
import com.victorious.launch.island.vault.IslandVaultActivity
import com.victorious.launch.core.island.IslandCommand
import com.victorious.launch.core.island.IslandCommands
import com.victorious.launch.core.island.IslandPolicy

/**
 * Runs inside the work profile (profile owner) to clone / freeze / hide.
 * Personal-profile UI sends [ACTION] through the cross-profile intent filter.
 */
class IslandCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = IslandAdminReceiver.component(context)
        if (!dpm.isProfileOwnerApp(context.packageName)) return
        val request =
            IslandCommands.parse(
                intent.getStringExtra(EXTRA_CMD),
                intent.getStringExtra(EXTRA_PACKAGE),
                intent.getBooleanExtra(EXTRA_ENABLED, false),
                intent.getBooleanExtra(EXTRA_CONFIRMED, false),
                intent.getStringExtra(EXTRA_PERMISSION),
                intent.getStringExtra(EXTRA_GRANT_STATE),
                intent.getIntExtra(EXTRA_COUNT, -1),
            ) ?: return
        if (IslandCommands.check(request) != null) return
        val pkg = request.packageName
        when (request.command) {
            IslandCommand.OFFLINE -> applyOffline(dpm, admin, request.enabled)
            IslandCommand.WIPE -> dpm.wipeData(0)
            IslandCommand.CLONE -> dpm.installExistingPackage(admin, pkg)
            IslandCommand.FREEZE -> dpm.setPackagesSuspended(admin, arrayOf(pkg), true)
            IslandCommand.UNFREEZE -> dpm.setPackagesSuspended(admin, arrayOf(pkg), false)
            IslandCommand.HIDE -> dpm.setApplicationHidden(admin, pkg, true)
            IslandCommand.UNHIDE -> dpm.setApplicationHidden(admin, pkg, false)
            IslandCommand.PERMISSION ->
                dpm.setPermissionGrantState(
                    admin,
                    pkg,
                    request.permission,
                    when (request.grantState) {
                        "granted" -> DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
                        "denied" -> DevicePolicyManager.PERMISSION_GRANT_STATE_DENIED
                        else -> DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT
                    },
                )
            IslandCommand.LOCK_SETUP -> openLockSetup(context)
            IslandCommand.WRONG_TRIES -> setWrongTries(context, dpm, admin, request.count)
            IslandCommand.VAULT -> openVault(context)
            IslandCommand.FIREWALL -> openFirewall(context)
        }
    }

    /** Android's "set new password" screen, started from the work profile, sets Island's own lock (the work challenge). */
    private fun openLockSetup(context: Context) {
        try {
            context.startActivity(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            say(context, "Island couldn't open the lock setup: ${e.javaClass.simpleName}")
        }
    }

    /** Turns on the Island-only share target, then opens the vault. Only Island's copy, the profile owner, gets here. */
    private fun openVault(context: Context) {
        context.packageManager.setComponentEnabledSetting(
            android.content.ComponentName(context.packageName, IslandVaultActivity.SHARE_ALIAS),
            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            android.content.pm.PackageManager.DONT_KILL_APP,
        )
        try {
            context.startActivity(IslandVaultActivity.intent(context))
        } catch (e: Exception) {
            say(context, "Island couldn't open the vault: ${e.javaClass.simpleName}")
        }
    }

    /** Opens the Island firewall screen. Only Island's copy, the profile owner, gets here. */
    private fun openFirewall(context: Context) {
        try {
            context.startActivity(Intent(context, IslandFirewallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            say(context, "Island couldn't open the firewall: ${e.javaClass.simpleName}")
        }
    }

    /** Island's copy says what happened, because it can't answer the personal profile. */
    private fun setWrongTries(context: Context, dpm: DevicePolicyManager, admin: android.content.ComponentName, tries: Int) {
        // Without Island's own lock, Android counts wrong tries at the phone's main lock screen
        // toward this limit (it still erases only Island). Only set a limit once Island has its own lock.
        if (tries > 0 && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P &&
            runCatching { dpm.isUsingUnifiedPassword(admin) }.getOrDefault(true)
        ) {
            say(context, "Island: set Island's own lock first. Without it, wrong tries at the phone's lock screen would count.")
            return
        }
        try {
            dpm.setMaximumFailedPasswordsForWipe(admin, tries)
            say(context, if (tries == 0) "Island: wipe after wrong tries is off." else "Island: erased after $tries wrong tries at its lock.")
        } catch (e: SecurityException) {
            // An Island made before this build may lack the wipe-data and watch-login policies. [Guessing]
            say(context, "Island refused the wrong-tries limit. Removing and creating Island again may be needed.")
        }
    }

    private fun say(context: Context, text: String) {
        try {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            // No looper in a background broadcast; the Island screen still shows what was asked.
        }
    }

    private fun applyOffline(dpm: DevicePolicyManager, admin: android.content.ComponentName, enabled: Boolean) {
        IslandPolicy.OFFLINE_RESTRICTIONS.forEach { key ->
            if (enabled) dpm.addUserRestriction(admin, key) else dpm.clearUserRestriction(admin, key)
        }
    }

    companion object {
        const val ACTION = "com.victorious.launch.action.ISLAND_CMD"
        const val EXTRA_CMD = "cmd"
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_ENABLED = "enabled"
        const val EXTRA_CONFIRMED = "confirmed"
        const val EXTRA_PERMISSION = "permission"
        const val EXTRA_GRANT_STATE = "grant_state"
        const val EXTRA_COUNT = "count"
        val CMD_CLONE = IslandCommand.CLONE.wire
        val CMD_FREEZE = IslandCommand.FREEZE.wire
        val CMD_UNFREEZE = IslandCommand.UNFREEZE.wire
        val CMD_HIDE = IslandCommand.HIDE.wire
        val CMD_UNHIDE = IslandCommand.UNHIDE.wire
        val CMD_OFFLINE = IslandCommand.OFFLINE.wire
        val CMD_WIPE = IslandCommand.WIPE.wire
        val CMD_LOCK_SETUP = IslandCommand.LOCK_SETUP.wire
        val CMD_WRONG_TRIES = IslandCommand.WRONG_TRIES.wire
        val CMD_VAULT = IslandCommand.VAULT.wire
        val CMD_FIREWALL = IslandCommand.FIREWALL.wire
    }
}
