package com.victorious.launch.island.wipe

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.victorious.launch.core.island.InactivityWipeSettings
import com.victorious.launch.core.island.UnlockMark
import com.victorious.launch.core.island.WipeClock

/**
 * The inactivity wipe's state, in its own preferences file so it is never part of a settings backup or export
 * (`allowBackup` is false for the app as a whole). Read and written only by the personal-profile copy.
 */
class InactivityWipeStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun settings(): InactivityWipeSettings =
        InactivityWipeSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            timeoutMs = prefs.getLong(KEY_TIMEOUT, InactivityWipeSettings.DEFAULT_TIMEOUT_MS),
        )

    fun lastUnlock(): UnlockMark? {
        if (!prefs.contains(KEY_WALL)) return null
        return UnlockMark(prefs.getLong(KEY_WALL, 0L), prefs.getLong(KEY_ELAPSED, 0L), prefs.getInt(KEY_BOOT, -1))
    }

    fun warned(): Set<Long> = prefs.getStringSet(KEY_WARNED, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    /** When a wipe was asked of the work-profile copy and not yet seen done, or 0. */
    fun wipeRequestedAtMs(): Long = prefs.getLong(KEY_WIPE_REQUESTED, 0L)

    /** Whether DroidCommand AI may erase Island for a remote wipe without asking on the phone. Off by default. */
    fun remoteWipeEnabled(): Boolean = prefs.getBoolean(KEY_REMOTE_ENABLED, false)

    fun setRemoteWipeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMOTE_ENABLED, enabled).commit()
    }

    /** The rooted whole-phone wipe: off by default. While on, remote wipes factory-reset the phone. */
    fun phoneWipeEnabled(): Boolean = prefs.getBoolean(KEY_PHONE_ENABLED, false)

    /** While the whole-phone wipe is on, whether the inactivity timer resets the phone too (else it erases Island). */
    fun phoneWipeOnTimer(): Boolean = phoneWipeEnabled() && prefs.getBoolean(KEY_PHONE_ON_TIMER, false)

    fun setPhoneWipe(settings: com.victorious.launch.core.island.PhoneWipeSettings) {
        prefs.edit().putBoolean(KEY_PHONE_ENABLED, settings.enabled).putBoolean(KEY_PHONE_ON_TIMER, settings.enabled && settings.onTimer).commit()
    }

    /**
     * When a factory reset was last asked and the phone is evidently still here, or 0. A reset erases this file, so a
     * value here means the reset didn't happen, and the next try erases Island instead.
     */
    fun phoneTriedAtMs(): Long = prefs.getLong(KEY_PHONE_TRIED, 0L)

    fun markPhoneTried(atWallMs: Long) {
        prefs.edit().putLong(KEY_PHONE_TRIED, atWallMs).commit()
    }

    /** The remote wipe that was accepted and not yet seen done, or null. */
    fun remoteWipeId(): String? = prefs.getString(KEY_REMOTE_WIPE_ID, null)

    fun markRemoteWipe(wipeId: String, atWallMs: Long) {
        prefs.edit().putString(KEY_REMOTE_WIPE_ID, wipeId).putLong(KEY_REMOTE_WIPE_AT, atWallMs).commit()
    }

    /** New settings. Turning the wipe on, or changing its length, counts as an unlock, so the countdown starts full. */
    fun setSettings(settings: InactivityWipeSettings, now: WipeClock) {
        val edit = prefs.edit().putBoolean(KEY_ENABLED, settings.enabled).putLong(KEY_TIMEOUT, settings.timeoutMs)
        if (settings.enabled) {
            putUnlock(edit, now)
        } else {
            edit.remove(KEY_WALL).remove(KEY_ELAPSED).remove(KEY_BOOT).remove(KEY_WARNED).remove(KEY_WIPE_REQUESTED)
        }
        edit.commit()
    }

    fun recordUnlock(now: WipeClock) {
        val edit = prefs.edit()
        putUnlock(edit, now)
        edit.commit()
    }

    fun addWarned(thresholdMs: Long) {
        prefs.edit().putStringSet(KEY_WARNED, (warned() + thresholdMs).map { it.toString() }.toSet()).commit()
    }

    fun markWipeRequested(atWallMs: Long) {
        prefs.edit().putLong(KEY_WIPE_REQUESTED, atWallMs).commit()
    }

    /**
     * After the work profile is gone: the inactivity wipe and the remote wipe both turn themselves off, so nothing is
     * left counting and a new Island doesn't inherit either switch.
     */
    fun clearAfterWipe() {
        prefs.edit().clear().commit()
    }

    private fun putUnlock(edit: android.content.SharedPreferences.Editor, now: WipeClock) {
        edit.putLong(KEY_WALL, now.wallMs).putLong(KEY_ELAPSED, now.elapsedMs).putInt(KEY_BOOT, now.bootCount)
            .remove(KEY_WARNED).remove(KEY_WIPE_REQUESTED)
    }

    companion object {
        private const val FILE = "island_inactivity_wipe"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_TIMEOUT = "timeout_ms"
        private const val KEY_WALL = "unlock_wall_ms"
        private const val KEY_ELAPSED = "unlock_elapsed_ms"
        private const val KEY_BOOT = "unlock_boot_count"
        private const val KEY_WARNED = "warned_thresholds"
        private const val KEY_WIPE_REQUESTED = "wipe_requested_at_ms"
        private const val KEY_REMOTE_ENABLED = "remote_wipe_enabled"
        private const val KEY_REMOTE_WIPE_ID = "remote_wipe_id"
        private const val KEY_REMOTE_WIPE_AT = "remote_wipe_at_ms"
        private const val KEY_PHONE_ENABLED = "phone_wipe_enabled"
        private const val KEY_PHONE_ON_TIMER = "phone_wipe_on_timer"
        private const val KEY_PHONE_TRIED = "phone_wipe_tried_at_ms"

        fun now(context: Context): WipeClock =
            WipeClock(
                wallMs = System.currentTimeMillis(),
                elapsedMs = SystemClock.elapsedRealtime(),
                bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1),
            )
    }
}
