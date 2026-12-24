package com.victorious.launch.island.wipe

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.victorious.launch.R
import com.victorious.launch.core.island.InactivityWipe
import com.victorious.launch.core.island.InactivityWipeSettings
import com.victorious.launch.core.island.WipeDecision
import com.victorious.launch.island.IslandManager

/**
 * Runs the inactivity wipe in VictorLaunch's personal-profile copy, which sees every unlock. The erase itself is the
 * existing signed Island `wipe` command, run by VictorLaunch's work-profile copy (the profile owner). Off until
 * DroidCommand AI turns it on and the owner confirms on this phone. See `docs/INACTIVITY_WIPE.md`.
 *
 * Every unlock and every boot is checked against the deadline first: an unlock after the deadline does not save the
 * profile. A wipe that can't run yet (Island paused, or the work-profile copy unreachable) is tried again every
 * [RETRY_MS] until the profile is gone; then the feature turns itself off.
 */
object InactivityWipeController {
    const val RETRY_MS: Long = 15L * 60L * 1000L
    private const val CHANNEL = "island_inactivity_wipe"
    private const val NOTIFY_WARNING = 7301
    private const val NOTIFY_WIPED = 7302

    /** What [remoteWipe] did. */
    enum class RemoteWipeStart { STARTED, ALREADY_UNDER_WAY, NO_ISLAND }

    /** What [remotePhoneWipe] did. */
    enum class PhoneWipeStart { RESETTING, ISLAND_INSTEAD, NOTHING_TO_ERASE }

    /** Registers the unlock listener and checks once. Called from `VictorLaunchApp.onCreate`. */
    fun start(context: Context) {
        if (inWorkProfile(context)) return
        ContextCompat.registerReceiver(
            context.applicationContext,
            UnlockReceiver(),
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        check(context)
    }

    /** The phone was unlocked (or booted, which needs the screen lock first). */
    fun onUnlock(context: Context) {
        if (inWorkProfile(context)) return
        val store = InactivityWipeStore(context)
        val now = InactivityWipeStore.now(context)
        if (InactivityWipe.decide(store.settings(), store.lastUnlock(), now, store.warned()) == WipeDecision.WipeNow) {
            wipe(context, store)
            return
        }
        if (store.settings().enabled) {
            store.recordUnlock(now)
            notifications(context)?.cancel(NOTIFY_WARNING)
        }
        check(context)
    }

    /** Re-reads the state, shows a due warning, wipes if the deadline passed, and schedules the next check. */
    fun check(context: Context) {
        if (inWorkProfile(context)) return
        val store = InactivityWipeStore(context)
        val remote = store.remoteWipeId() != null
        if (store.wipeRequestedAtMs() > 0L || remote) {
            if (!IslandManager(context).hasWorkProfile()) {
                store.clearAfterWipe()
                cancelAlarm(context)
                notify(context, NOTIFY_WIPED, context.getString(if (remote) R.string.island_remote_wipe_done else R.string.island_wipe_done))
                return
            }
            if (remote) {
                // An accepted remote wipe runs to the end whatever the inactivity wipe's settings say.
                wipe(context, store)
                return
            }
        }
        when (val d = InactivityWipe.decide(store.settings(), store.lastUnlock(), InactivityWipeStore.now(context), store.warned())) {
            WipeDecision.Off -> cancelAlarm(context)
            WipeDecision.WipeNow -> wipe(context, store)
            is WipeDecision.Wait -> {
                d.warning?.let {
                    notify(context, NOTIFY_WARNING, context.getString(R.string.island_wipe_warning, (it / InactivityWipeSettings.HOUR_MS).toInt()))
                    store.addWarned(it)
                }
                schedule(context, d.checkAgainInMs)
            }
        }
    }

    /**
     * Start erasing Island for remote wipe [wipeId]. The caller checked that the remote wipe is on. A wipe already
     * under way is left as it is, so a repeated request starts nothing new.
     */
    fun remoteWipe(context: Context, wipeId: String): RemoteWipeStart {
        val store = InactivityWipeStore(context)
        if (store.remoteWipeId() != null) return RemoteWipeStart.ALREADY_UNDER_WAY
        if (!IslandManager(context).hasWorkProfile()) return RemoteWipeStart.NO_ISLAND
        store.markRemoteWipe(wipeId, System.currentTimeMillis())
        wipe(context, store)
        return RemoteWipeStart.STARTED
    }

    /**
     * Factory-reset the whole phone for remote wipe [wipeId]; the caller checked that the whole-phone wipe is on. When
     * root fails, Island is erased instead, which is less than the owner allowed. A reset that is asked but doesn't
     * happen is caught by the next check, which then erases Island.
     */
    fun remotePhoneWipe(context: Context, wipeId: String): PhoneWipeStart {
        val store = InactivityWipeStore(context)
        if (store.phoneTriedAtMs() == 0L) {
            store.markPhoneTried(System.currentTimeMillis())
            if (PhoneWiper.factoryReset(context).ok) {
                store.markRemoteWipe(wipeId, System.currentTimeMillis())
                schedule(context, RETRY_MS)
                return PhoneWipeStart.RESETTING
            }
        }
        return when (remoteWipe(context, wipeId)) {
            RemoteWipeStart.NO_ISLAND -> PhoneWipeStart.NOTHING_TO_ERASE
            else -> PhoneWipeStart.ISLAND_INSTEAD
        }
    }

    private fun wipe(context: Context, store: InactivityWipeStore) {
        // The owner chose the whole phone for the timer: try a factory reset once; if the phone is still here at the
        // next try, erase Island as usual. A remote Island wipe under way is never turned into a reset.
        if (store.phoneWipeOnTimer() && store.remoteWipeId() == null && store.phoneTriedAtMs() == 0L) {
            store.markPhoneTried(System.currentTimeMillis())
            if (PhoneWiper.factoryReset(context).ok) {
                schedule(context, RETRY_MS)
                return
            }
        }
        val island = IslandManager(context)
        if (!island.hasWorkProfile()) {
            // Nothing left to erase.
            store.clearAfterWipe()
            cancelAlarm(context)
            return
        }
        if (!island.mayManage()) {
            // The work profile here wasn't made by VictorLaunch: never erase it, and stop retrying.
            cancelAlarm(context)
            return
        }
        store.markWipeRequested(System.currentTimeMillis())
        runCatching { island.wipeProfile(confirmed = true) }
        schedule(context, RETRY_MS)
    }

    private fun inWorkProfile(context: Context): Boolean = runCatching { IslandManager(context).isProfileOwner() }.getOrDefault(false)

    private fun schedule(context: Context, inMs: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + inMs, alarmIntent(context))
    }

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmIntent(context))
    }

    private fun alarmIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, InactivityWipeAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun notifications(context: Context): NotificationManager? = context.getSystemService(NotificationManager::class.java)

    /**
     * Shown on the lock screen on purpose: the person who needs it is looking at a locked phone. It says only that
     * unlocking keeps Island's apps and data, nothing about the apps themselves.
     */
    private fun notify(context: Context, id: Int, text: String) {
        val nm = notifications(context) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.island_wipe_channel), NotificationManager.IMPORTANCE_HIGH),
        )
        val n =
            androidx.core.app.NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(context.getString(R.string.island_wipe_title))
                .setContentText(text)
                .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                .build()
        runCatching { nm.notify(id, n) }
    }

    private class UnlockReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) onUnlock(context)
        }
    }
}

/** The scheduled check. Not exported: only this app's own alarm sends it. */
class InactivityWipeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        InactivityWipeController.check(context)
    }
}

/**
 * BOOT_COMPLETED is sent only after the screen lock was entered once, so it counts as an unlock. A deadline that
 * passed while the phone was off is checked first and still wipes.
 */
class InactivityWipeBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) InactivityWipeController.onUnlock(context)
    }
}
