package com.victorious.launch.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import com.victorious.launch.mods.ModsGate
import com.victorious.launch.mods.ModsTool
import com.victorious.launch.mods.RootModuleKind
import com.victorious.launch.prefs.AppSettings
import rikka.shizuku.Shizuku
import java.io.File

data class PrivilegedResult(val ok: Boolean, val detail: String)

/**
 * Binds a Shizuku UserService only after the user has enabled Shizuku
 * in Settings and granted the binder permission.
 *
 * [Shizuku.bindUserService] is asynchronous and its callback typically
 * arrives on the main thread, so we never block waiting for it (that
 * would deadlock). The first tap after enable may return a "binding"
 * message; [refreshBinding] is also invoked from [ShizukuSession] binder
 * listeners so a follow-up tap sees the service.
 */
class PrivilegedOps(
    private val context: Context,
    private val settings: AppSettings,
    private val session: ShizukuSession,
) {
    @Volatile
    private var service: IPrivilegedService? = null

    private val args: Shizuku.UserServiceArgs =
        Shizuku.UserServiceArgs(ComponentName(context, PrivilegedUserService::class.java))
            .daemon(false)
            .processNameSuffix("priv")
            .debuggable(false)
            .version(7)

    private val connection =
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                service = if (binder != null) IPrivilegedService.Stub.asInterface(binder) else null
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
            }
        }

    fun refreshBinding() {
        val snap = session.snapshot()
        if (!snap.ready) {
            unbind()
            return
        }
        if (service != null) return
        try {
            Shizuku.bindUserService(args, connection)
        } catch (_: Exception) {
        }
    }

    fun unbind() {
        try {
            Shizuku.unbindUserService(args, connection, true)
        } catch (_: Exception) {
        }
        service = null
    }

    /** True when Shizuku is enabled in Settings, the binder is alive and permission is granted. */
    fun isReady(): Boolean = settings.isShizukuEnabled() && session.snapshot().ready

    /**
     * Runs an argv as the Shizuku user (shell or root). Only called from on-device UI after a
     * user tap; the bridge has no path to this.
     */
    fun exec(argv: List<String>): PrivilegedResult = call("exec") { it.exec(argv.toTypedArray()) }

    /**
     * Installs a fleet APK that the update job has already verified (checksum, pinned signer,
     * package name). Waits up to [bindTimeoutMs] for the service to bind, so call it off the main
     * thread.
     */
    fun installApk(apk: File, bindTimeoutMs: Long = 5_000): PrivilegedResult {
        if (isReady() && service == null) {
            Handler(Looper.getMainLooper()).post { refreshBinding() }
            val end = SystemClock.uptimeMillis() + bindTimeoutMs
            while (service == null && SystemClock.uptimeMillis() < end) Thread.sleep(100)
        }
        return call("install") { svc ->
            ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                svc.installApk(pfd, apk.length(), context.packageName)
            }
        }
    }

    fun freeze(packageName: String, frozen: Boolean, userId: Int = 0): PrivilegedResult =
        call("freeze") { it.freeze(packageName, frozen, userId) }

    fun hide(packageName: String, hidden: Boolean, userId: Int = 0): PrivilegedResult =
        call("hide") { it.hide(packageName, hidden, userId) }

    fun forceStop(packageName: String, userId: Int = 0): PrivilegedResult =
        call("force-stop") { it.forceStop(packageName, userId) }

    fun grantUsageAccess(packageName: String): PrivilegedResult =
        call("usage-access") { it.grantUsageAccess(packageName) }

    fun createManagedProfile(name: String): PrivilegedResult =
        call("create-profile") { it.createManagedProfile(name) }

    fun quietMode(userId: Int, quiet: Boolean): PrivilegedResult =
        call("quiet-mode") { it.quietMode(userId, quiet) }

    fun installExisting(packageName: String, userId: Int): PrivilegedResult =
        call("install-existing") { it.installExisting(packageName, userId) }

    fun grantWriteSecureSettings(packageName: String): PrivilegedResult =
        gated(ModsTool.GETO, "grant-secure-settings") { it.grantWriteSecureSettings(packageName) }

    fun listAdbModules(): PrivilegedResult =
        gated(ModsTool.LSPOSED, "list-adb-modules") { it.listAdbModules() }

    fun packagePath(packageName: String): PrivilegedResult =
        gated(ModsTool.LSPATCH, "package-path") { it.packagePath(packageName) }

    fun installRootModule(kind: RootModuleKind, zipPath: String): PrivilegedResult =
        gated(ModsTool.MMRL, "install-root-module") { it.installRootModule(kind.id, zipPath) }

    fun setAllowedNetworkTypes(bitmask: Long): PrivilegedResult {
        if (!settings.isNetworkMonitorEnabled()) {
            return PrivilegedResult(false, "Enable Network Monitor first")
        }
        return call("allowed-network-types") { it.setAllowedNetworkTypes(bitmask) }
    }

    fun setAllowed2g(allowed: Boolean): PrivilegedResult {
        if (!settings.isNetworkMonitorEnabled()) {
            return PrivilegedResult(false, "Enable Network Monitor first")
        }
        return call("allowed-2g") { it.setAllowed2g(allowed) }
    }

    fun setPreferredNetworkMode(mode: Int): PrivilegedResult {
        if (!settings.isNetworkMonitorEnabled()) {
            return PrivilegedResult(false, "Enable Network Monitor first")
        }
        return call("preferred-network-mode") { it.setPreferredNetworkMode(mode) }
    }

    fun radioRecover(): PrivilegedResult {
        if (!settings.isNetworkMonitorEnabled()) {
            return PrivilegedResult(false, "Enable Network Monitor first")
        }
        return call("radio-recover") { it.radioRecover() }
    }

    private fun gated(
        tool: ModsTool,
        op: String,
        body: (IPrivilegedService) -> String,
    ): PrivilegedResult {
        if (!ModsGate.canUse(settings.isModsMasterEnabled(), settings.isModEnabled(tool))) {
            return PrivilegedResult(false, "Enable Mods and ${tool.title} first")
        }
        return call(op, body)
    }

    private fun call(op: String, body: (IPrivilegedService) -> String): PrivilegedResult {
        if (!settings.isShizukuEnabled()) {
            return PrivilegedResult(false, "Shizuku is off (Settings → Shizuku)")
        }
        val snap = session.snapshot()
        if (!snap.ready) {
            return PrivilegedResult(
                false,
                when {
                    !snap.binderAlive -> "Shizuku binder is not running. Start it (wireless debugging, adb, or root)."
                    !snap.permissionGranted -> "Shizuku permission not granted"
                    else -> "Shizuku is not ready"
                },
            )
        }
        refreshBinding()
        val svc = service
        if (svc == null) {
            return PrivilegedResult(false, "Shizuku UserService binding… try $op again")
        }
        return try {
            val detail = body(svc)
            PrivilegedResult(ok = !detail.startsWith("error"), detail = detail)
        } catch (e: Exception) {
            PrivilegedResult(false, e.message ?: op)
        }
    }
}
