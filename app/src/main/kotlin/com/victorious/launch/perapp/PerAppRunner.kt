package com.victorious.launch.perapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import com.victorious.launch.core.perapp.PerAppNamespace
import com.victorious.launch.core.perapp.PerAppSettings
import com.victorious.launch.core.perapp.PerAppWrite
import com.victorious.launch.prefs.AppSettings

/**
 * Applies an app's settings just before VictorLaunch opens it, and puts them back when home
 * shows again. Writes go only through VictorLaunch's own WRITE_SECURE_SETTINGS (granted once
 * through Shizuku or ADB), never a shell, so putting things back still works if Shizuku stops.
 */
object PerAppRunner {
    private const val TAG = "PerAppRunner"

    fun canWrite(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Package whose changes are waiting to be put back, if any. */
    fun pendingPackage(settings: AppSettings): String? = PerAppSettings.decodeSnapshot(settings.perAppPending())?.packageName

    /** Call right before opening [packageName]. Never throws: a failed write must not stop the launch. */
    @Synchronized
    fun beforeLaunch(context: Context, settings: AppSettings, packageName: String) {
        try {
            restoreLocked(context, settings)
            val choices = settings.perAppProfiles()[packageName] ?: return
            if (!canWrite(context)) return
            val plan = PerAppSettings.planApply(packageName, choices) { ns, key -> read(context, ns, key) }
            if (plan.writes.isEmpty()) return
            // Record first, so a crash between the writes still leaves a way back.
            settings.setPerAppPending(PerAppSettings.encodeSnapshot(plan.snapshot))
            plan.writes.forEach { write(context, it) }
        } catch (e: Exception) {
            Log.w(TAG, "apply failed", e)
        }
    }

    /** Call when home shows. Returns how many settings were put back. */
    @Synchronized
    fun restore(context: Context, settings: AppSettings): Int =
        try {
            restoreLocked(context, settings)
        } catch (e: Exception) {
            Log.w(TAG, "restore failed", e)
            0
        }

    private fun restoreLocked(context: Context, settings: AppSettings): Int {
        val raw = settings.perAppPending() ?: return 0
        val snapshot = PerAppSettings.decodeSnapshot(raw)
        if (snapshot == null) {
            settings.setPerAppPending(null)
            return 0
        }
        // Without the permission nothing can be written; keep the record for when it comes back.
        if (!canWrite(context)) return 0
        val writes = PerAppSettings.planRestore(snapshot) { ns, key -> read(context, ns, key) }
        val done = writes.count { write(context, it) }
        settings.setPerAppPending(null)
        return done
    }

    private fun read(context: Context, ns: PerAppNamespace, key: String): String? =
        try {
            when (ns) {
                PerAppNamespace.GLOBAL -> Settings.Global.getString(context.contentResolver, key)
                PerAppNamespace.SECURE -> Settings.Secure.getString(context.contentResolver, key)
            }
        } catch (_: Exception) {
            null
        }

    private fun write(context: Context, w: PerAppWrite): Boolean =
        try {
            when (w.namespace) {
                PerAppNamespace.GLOBAL -> Settings.Global.putString(context.contentResolver, w.key, w.value)
                PerAppNamespace.SECURE -> Settings.Secure.putString(context.contentResolver, w.key, w.value)
            }
        } catch (e: Exception) {
            Log.w(TAG, "write ${w.key} failed", e)
            false
        }
}
