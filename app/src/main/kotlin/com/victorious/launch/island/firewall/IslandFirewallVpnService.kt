package com.victorious.launch.island.firewall

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.victorious.launch.core.island.IslandFirewall
import java.io.FileInputStream
import java.io.IOException

/**
 * The Island firewall. Runs only in Island's copy of VictorLaunch (the profile owner). It takes in only the Island
 * apps the owner picked and drops what they send, so they can't reach the internet; every other app goes around it.
 * Nothing is forwarded, logged or inspected. Android asks the owner to allow the VPN the first time.
 */
class IslandFirewallVpnService : VpnService() {
    @Volatile private var tunnel: ParcelFileDescriptor? = null
    private var reader: Thread? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_STOP || !inIsland(this)) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        val blocked = IslandFirewall.clean(IslandFirewallStore.read(this), packageName)
        if (IslandFirewall.startProblem(blocked) != null) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        shutdown()
        val builder =
            Builder()
                .setSession("Island firewall")
                .addAddress("10.215.0.1", 32)
                .addAddress("fd00:215::1", 128)
                .addRoute("0.0.0.0", 0)
                .addRoute("::", 0)
                .setBlocking(true)
        var added = 0
        for (pkg in blocked) {
            // An app that was uninstalled since it was picked is skipped, never turned into "block everything".
            if (runCatching { builder.addAllowedApplication(pkg) }.isSuccess) added++
        }
        if (added == 0) {
            stopSelf()
            return START_NOT_STICKY
        }
        val fd =
            try {
                builder.establish()
            } catch (_: Exception) {
                null
            } ?: run {
                stopSelf()
                return START_NOT_STICKY
            }
        tunnel = fd
        IslandFirewallStore.setRunning(this, true)
        reader = Thread({ drain(fd) }, "island-firewall").also { it.start() }
        return START_STICKY
    }

    /** Reads and throws away every packet, which is what blocks the picked apps. */
    private fun drain(fd: ParcelFileDescriptor) {
        val buffer = ByteArray(32 * 1024)
        try {
            FileInputStream(fd.fileDescriptor).use { input ->
                while (!Thread.currentThread().isInterrupted) {
                    if (input.read(buffer) < 0) break
                }
            }
        } catch (_: IOException) {
            // The tunnel was closed.
        }
    }

    private fun shutdown() {
        reader?.interrupt()
        reader = null
        runCatching { tunnel?.close() }
        tunnel = null
        IslandFirewallStore.setRunning(this, false)
    }

    override fun onRevoke() {
        shutdown()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.victorious.launch.island.firewall.START"
        const val ACTION_STOP = "com.victorious.launch.island.firewall.STOP"

        fun inIsland(context: Context): Boolean =
            context.getSystemService(DevicePolicyManager::class.java).isProfileOwnerApp(context.packageName)
    }
}

/** The picked Island apps and whether the firewall is on, in Island's own private preferences. */
object IslandFirewallStore {
    private const val PREFS = "island_firewall"
    private const val KEY_BLOCKED = "blocked"
    private const val KEY_RUNNING = "running"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(context: Context): Set<String> = prefs(context).getStringSet(KEY_BLOCKED, emptySet()).orEmpty().toSet()

    fun write(
        context: Context,
        picked: Set<String>,
    ) {
        prefs(context).edit().putStringSet(KEY_BLOCKED, IslandFirewall.clean(picked, context.packageName).toSet()).apply()
    }

    fun running(context: Context): Boolean = prefs(context).getBoolean(KEY_RUNNING, false)

    fun setRunning(
        context: Context,
        on: Boolean,
    ) {
        prefs(context).edit().putBoolean(KEY_RUNNING, on).apply()
    }
}
