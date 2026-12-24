package com.victorious.launch.battery

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.victorious.launch.R
import com.victorious.launch.core.battery.BatteryAlert
import com.victorious.launch.prefs.AppSettings
import java.util.concurrent.TimeUnit

/**
 * Low battery alert. Android only tells a running app about battery changes, so this uses two
 * light paths and no foreground service:
 *
 * - While VictorLaunch's process is alive (it is the Home app, so Android keeps it most of the
 *   time) a receiver registered at runtime hears every ACTION_BATTERY_CHANGED and checks at once.
 * - A WorkManager job every 15 minutes reads the battery in case the process was killed. Android
 *   batches it with other jobs and holds it during Doze, so it costs close to nothing, and it
 *   survives a reboot.
 *
 * The rules (fire once per discharge, re-arm on charge) live in :core [BatteryAlert].
 *
 * Victorious Framework
 */
object BatteryAlerts {
    const val CHANNEL_ID = "low_battery"
    const val NOTIFICATION_ID = 0x5BA7
    const val PERIODIC = "battery_alert_periodic"
    private const val PERIOD_MINUTES = 15L

    data class Reading(val pct: Int?, val charging: Boolean)

    private var receiver: BroadcastReceiver? = null

    @Volatile
    private var maybePosted = true

    /** Starts or stops watching so it matches the setting. Call at app start and after the setting changes. */
    @Synchronized
    fun sync(context: Context) {
        val app = context.applicationContext
        val settings = AppSettings(app)
        if (settings.isBatteryAlertEnabled()) {
            ensureChannel(app)
            if (receiver == null) {
                val r =
                    object : BroadcastReceiver() {
                        override fun onReceive(c: Context, intent: Intent) {
                            check(c, fromIntent(intent))
                        }
                    }
                // Registering for a sticky broadcast delivers the current battery state right away.
                ContextCompat.registerReceiver(
                    app,
                    r,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                receiver = r
            }
            try {
                val periodic = PeriodicWorkRequestBuilder<BatteryAlertWorker>(PERIOD_MINUTES, TimeUnit.MINUTES).build()
                WorkManager.getInstance(app).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, periodic)
            } catch (_: IllegalStateException) {
                // WorkManager not initialized (tests). The runtime receiver still works.
            }
        } else {
            receiver?.let {
                try {
                    app.unregisterReceiver(it)
                } catch (_: IllegalArgumentException) {
                }
            }
            receiver = null
            try {
                WorkManager.getInstance(app).cancelUniqueWork(PERIODIC)
            } catch (_: IllegalStateException) {
            }
            cancel(app)
        }
    }

    /** Reads the battery now from the sticky ACTION_BATTERY_CHANGED intent. */
    fun read(context: Context): Reading =
        fromIntent(context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))

    fun fromIntent(intent: Intent?): Reading {
        if (intent == null) return Reading(null, false)
        val pct = BatteryAlert.percent(intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1))
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val charging =
            plugged != 0 ||
                status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        return Reading(pct, charging)
    }

    /** Applies one reading: posts the alert, re-arms it or clears it. Returns true when it posted. */
    @Synchronized
    fun check(context: Context, reading: Reading): Boolean {
        val app = context.applicationContext
        val settings = AppSettings(app)
        val threshold = settings.batteryAlertPct()
        val armed = settings.isBatteryAlertArmed()
        val decision = BatteryAlert.decide(settings.isBatteryAlertEnabled(), threshold, armed, reading.pct, reading.charging)
        if (decision.clear && maybePosted) cancel(app)
        if (decision.notify) {
            // Blocked notifications would swallow the one alert of this discharge, so stay armed.
            if (!canPost(app)) return false
            post(app, reading.pct ?: threshold, threshold)
        }
        if (decision.armed != armed) settings.setBatteryAlertArmed(decision.armed)
        return decision.notify
    }

    /** True when Android will show the alert: the app's notifications and the low battery channel are both allowed. */
    fun canPost(context: Context): Boolean {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        val nm = NotificationManagerCompat.from(app)
        if (!nm.areNotificationsEnabled()) return false
        val channel = nm.getNotificationChannel(CHANNEL_ID)
        return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun needsPermissionPrompt(): Boolean = Build.VERSION.SDK_INT >= 33

    /** System screen for this app's notifications, to turn them back on. */
    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel =
            NotificationChannel(CHANNEL_ID, context.getString(R.string.battery_alert_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.battery_alert_channel_description)
            }
        nm.createNotificationChannel(channel)
    }

    private fun post(app: Context, levelPct: Int, thresholdPct: Int) {
        ensureChannel(app)
        val notification =
            NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_battery_alert)
                .setContentTitle(BatteryAlert.title(levelPct))
                .setContentText(BatteryAlert.body(thresholdPct))
                .setStyle(NotificationCompat.BigTextStyle().bigText(BatteryAlert.body(thresholdPct)))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(batteryScreen(app))
                .build()
        try {
            NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, notification)
            maybePosted = true
        } catch (_: SecurityException) {
        }
    }

    private fun cancel(app: Context) {
        NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID)
        maybePosted = false
    }

    /** Tap opens Android's battery usage screen, or Settings where a phone has none. */
    private fun batteryScreen(app: Context): PendingIntent {
        val usage = Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
        val target = if (usage.resolveActivity(app.packageManager) != null) usage else Intent(Settings.ACTION_SETTINGS)
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(app, NOTIFICATION_ID, target, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

/** The 15-minute fallback check for when VictorLaunch's process was not running. */
class BatteryAlertWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val app = applicationContext
        if (!AppSettings(app).isBatteryAlertEnabled()) return Result.success()
        BatteryAlerts.check(app, BatteryAlerts.read(app))
        return Result.success()
    }
}
