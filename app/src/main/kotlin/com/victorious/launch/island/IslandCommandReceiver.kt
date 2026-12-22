package com.victorious.launch.island

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.victorious.launch.core.island.IslandCommand
import com.victorious.launch.core.island.IslandCommands
import com.victorious.launch.core.island.IslandPolicy

/**
 * Runs inside the work profile (profile owner) to clone / freeze / hide.
 * Personal-profile UI sends [IslandCommands.ACTION] through the cross-profile intent filter.
 * Reading and validating the command lives in `:core` ([IslandCommands.parse]); this class
 * only runs it.
 */
class IslandCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != IslandCommands.ACTION) return
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        if (!dpm.isProfileOwnerApp(context.packageName)) return
        val command = readCommand(intent) ?: return
        run(dpm, IslandAdminReceiver.component(context), command)
    }

    companion object {
        fun readCommand(intent: Intent): IslandCommand? =
            IslandCommands.parse(
                cmd = intent.getStringExtra(IslandCommands.EXTRA_CMD),
                packageName = intent.getStringExtra(IslandCommands.EXTRA_PACKAGE),
                enabled = intent.getBooleanExtra(IslandCommands.EXTRA_ENABLED, false),
                confirmed = intent.getBooleanExtra(IslandCommands.EXTRA_CONFIRMED, false),
            )

        /** Runs [command] as profile owner. Callers check profile ownership first. */
        fun run(dpm: DevicePolicyManager, admin: ComponentName, command: IslandCommand) {
            when (command) {
                is IslandCommand.Clone -> dpm.installExistingPackage(admin, command.packageName)
                is IslandCommand.Freeze -> dpm.setPackagesSuspended(admin, arrayOf(command.packageName), true)
                is IslandCommand.Unfreeze -> dpm.setPackagesSuspended(admin, arrayOf(command.packageName), false)
                is IslandCommand.Hide -> dpm.setApplicationHidden(admin, command.packageName, true)
                is IslandCommand.Unhide -> dpm.setApplicationHidden(admin, command.packageName, false)
                is IslandCommand.Offline ->
                    IslandPolicy.OFFLINE_RESTRICTIONS.forEach { key ->
                        if (command.enabled) dpm.addUserRestriction(admin, key) else dpm.clearUserRestriction(admin, key)
                    }
                // Only reachable through IslandCommands.wipe/parse, which require a confirm.
                IslandCommand.Wipe -> dpm.wipeData(0)
            }
        }
    }
}
