package com.victorious.launch.island

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
        val CMD_CLONE = IslandCommand.CLONE.wire
        val CMD_FREEZE = IslandCommand.FREEZE.wire
        val CMD_UNFREEZE = IslandCommand.UNFREEZE.wire
        val CMD_HIDE = IslandCommand.HIDE.wire
        val CMD_UNHIDE = IslandCommand.UNHIDE.wire
        val CMD_OFFLINE = IslandCommand.OFFLINE.wire
        val CMD_WIPE = IslandCommand.WIPE.wire
    }
}
