package com.victorious.launch.fleet

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.victorious.launch.core.fleet.FleetInstallRoute
import com.victorious.launch.core.fleet.FleetPlanRow
import com.victorious.launch.core.fleet.FleetUpdateState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Fleet installs and updates that keep going after you leave Install / Update. A tap enqueues a
 * [FleetUpdateWorker] (WorkManager, expedited, foreground with a progress notification); the
 * screen only watches [states]. Android's own install result comes back to
 * [FleetInstallResultReceiver].
 */
object FleetUpdates {
    const val KEY_APP = "app"
    const val KEY_NAME = "name"
    const val KEY_ROUTE = "route"
    private const val TAG = "fleet-update"
    private const val CHANNEL_PROGRESS = "fleet_update_progress"
    private const val CHANNEL_RESULT = "fleet_update_result"
    private const val PREFS = "fleet_updates"
    private const val KEY_SILENT = "silent_install"

    private val _states = MutableStateFlow<Map<String, FleetUpdateState>>(emptyMap())

    /** Per app: what its background job is doing. Empty for apps with no job. */
    val states: StateFlow<Map<String, FleetUpdateState>> = _states.asStateFlow()

    /** Android's confirm sheet for apps waiting on a tap, so the open screen can show it too. */
    private val confirms = java.util.concurrent.ConcurrentHashMap<String, Intent>()

    /** Apps whose install Android asked you to confirm (so the result says "installed", not "without a prompt"). */
    private val asked = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

    fun set(appId: String, state: FleetUpdateState) = _states.update { it + (appId to state) }

    fun clear(appId: String) {
        confirms.remove(appId)
        _states.update { it - appId }
    }

    fun enqueue(context: Context, row: FleetPlanRow) {
        val appId = row.app.applicationId
        if (_states.value[appId]?.running == true) return
        asked.remove(appId)
        set(appId, FleetUpdateState.Queued)
        val request =
            OneTimeWorkRequestBuilder<FleetUpdateWorker>()
                .setInputData(workDataOf(KEY_APP to appId, KEY_NAME to row.app.name))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag(TAG)
                .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(workName(appId), ExistingWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context, appId: String) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(workName(appId))
        clear(appId)
        notificationManager(context).cancel(progressId(appId))
    }

    private fun workName(appId: String) = "fleet-update-$appId"

    // --- Settings -------------------------------------------------------------------------

    /**
     * "Install fleet updates without asking": use Shizuku or root, when you've already turned
     * those on, so Android shows no prompt. On by default; Shizuku and root stay opt-in elsewhere.
     */
    fun silentAllowed(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SILENT, true)

    fun setSilentAllowed(context: Context, allowed: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SILENT, allowed).apply()
    }

    /** The installer of record of [packageName] on this phone, or null. */
    fun installerOf(context: Context, packageName: String): String? =
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                context.packageManager.getInstallSourceInfo(packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(packageName)
            }
        } catch (_: Exception) {
            null
        }

    // --- Confirm sheet --------------------------------------------------------------------

    fun needsConfirm(context: Context, appId: String, appName: String, confirm: Intent) {
        asked += appId
        confirms[appId] = confirm
        set(appId, FleetUpdateState.NeedsConfirm)
        val tap =
            PendingIntent.getActivity(
                context,
                resultId(appId),
                Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        notify(
            context,
            resultId(appId),
            NotificationCompat.Builder(context, CHANNEL_RESULT)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Tap to finish installing $appName")
                .setContentText("Downloaded and checked. Android wants your OK for this one.")
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build(),
        )
        // When you're on the home screen VictorLaunch is in front, so the sheet opens right away.
        // Elsewhere Android blocks this start and the notification above is the way in.
        try {
            context.startActivity(Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    /** The confirm sheet for an app that is waiting on a tap (for the open screen's button). */
    fun pendingConfirm(appId: String): Intent? = confirms[appId]

    fun wasAsked(appId: String): Boolean = appId in asked

    // --- Results --------------------------------------------------------------------------

    fun finished(context: Context, appId: String, appName: String, route: FleetInstallRoute) {
        val state = FleetUpdateState.Done(route, asked = wasAsked(appId))
        confirms.remove(appId)
        asked.remove(appId)
        set(appId, state)
        notificationManager(context).cancel(progressId(appId))
        notify(
            context,
            resultId(appId),
            NotificationCompat.Builder(context, CHANNEL_RESULT)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("$appName is up to date")
                .setContentText(state.describe(appName))
                .setContentIntent(context.packageManager.getLaunchIntentForPackage(appId)?.let {
                    PendingIntent.getActivity(context, resultId(appId), it, PendingIntent.FLAG_IMMUTABLE)
                })
                .setAutoCancel(true)
                .build(),
        )
    }

    fun failed(context: Context, appId: String, appName: String, state: FleetUpdateState.Failed) {
        confirms.remove(appId)
        asked.remove(appId)
        set(appId, state)
        notificationManager(context).cancel(progressId(appId))
        notify(
            context,
            resultId(appId),
            NotificationCompat.Builder(context, CHANNEL_RESULT)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("$appName didn't install")
                .setContentText(state.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(state.message))
                .setAutoCancel(true)
                .build(),
        )
    }

    // --- Progress notification (the worker's foreground notification) ------------------------

    fun foregroundInfo(context: Context, appId: String, appName: String, state: FleetUpdateState, workId: UUID?): ForegroundInfo {
        val notification = progressNotification(context, appId, appName, state, workId)
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(progressId(appId), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(progressId(appId), notification)
        }
    }

    fun showProgress(context: Context, appId: String, appName: String, state: FleetUpdateState, workId: UUID?) {
        notify(context, progressId(appId), progressNotification(context, appId, appName, state, workId))
    }

    private fun progressNotification(context: Context, appId: String, appName: String, state: FleetUpdateState, workId: UUID?): Notification {
        ensureChannels(context)
        val b =
            NotificationCompat.Builder(context, CHANNEL_PROGRESS)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(if (appName.isBlank()) "Fleet update" else "Updating $appName")
                .setContentText(state.describe(appName).removePrefix("$appName: "))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
        when (state) {
            is FleetUpdateState.Downloading -> b.setProgress(100, (state.fraction * 100).toInt(), state.totalBytes <= 0)
            else -> b.setProgress(0, 0, true)
        }
        if (workId != null) {
            b.addAction(0, "Cancel", WorkManager.getInstance(context.applicationContext).createCancelPendingIntent(workId))
        }
        return b.build()
    }

    private fun notify(context: Context, id: Int, notification: Notification) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            notificationManager(context).notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = notificationManager(context)
        if (nm.getNotificationChannel(CHANNEL_PROGRESS) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_PROGRESS, "Fleet update progress", NotificationManager.IMPORTANCE_LOW))
        }
        if (nm.getNotificationChannel(CHANNEL_RESULT) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_RESULT, "Fleet update results", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    private fun notificationManager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private fun progressId(appId: String) = 0x46000 + (appId.hashCode() and 0xFFF) * 2

    private fun resultId(appId: String) = progressId(appId) + 1
}
