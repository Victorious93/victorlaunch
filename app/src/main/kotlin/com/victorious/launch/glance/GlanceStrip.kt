package com.victorious.launch.glance

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.victorious.launch.core.glance.Glance
import com.victorious.launch.core.glance.GlanceEvent
import com.victorious.launch.core.glance.GlanceInput
import com.victorious.launch.core.glance.GlanceKind
import com.victorious.launch.core.glance.GlanceLine
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * At a Glance strip on the first home page: date, next alarm, next calendar event (opt-in) and
 * charging / low battery. Reads only public APIs, refreshes once a minute while shown, and keeps
 * nothing. Calendar needs READ_CALENDAR and its own switch; without them no event is shown.
 */
object GlanceSource {
    private const val LOOKAHEAD_MS = 36L * 60 * 60 * 1000
    private const val LOOKBACK_MS = 10L * 60 * 1000

    fun calendarGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun read(context: Context, withCalendar: Boolean): GlanceInput {
        val now = System.currentTimeMillis()
        val alarm =
            try {
                context.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock?.triggerTime
            } catch (_: SecurityException) {
                null
            }
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else null
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val base =
            GlanceInput(
                nowMs = now,
                zone = ZoneId.systemDefault(),
                nextAlarmMs = alarm,
                batteryPct = pct,
                charging = charging,
                use24h = DateFormat.is24HourFormat(context),
            )
        if (!withCalendar || !calendarGranted(context)) return base
        return base.copy(nextEvent = nextEvent(context, base))
    }

    /** The first upcoming instance that the strip would actually show. */
    private fun nextEvent(context: Context, base: GlanceInput): GlanceEvent? {
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, base.nowMs - LOOKBACK_MS)
        ContentUris.appendId(builder, base.nowMs + LOOKAHEAD_MS)
        val projection =
            arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY,
            )
        try {
            context.contentResolver.query(
                builder.build(),
                projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.ALL_DAY} ASC, ${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                var count = 0
                while (c.moveToNext() && count < 50) {
                    count++
                    val e = GlanceEvent(c.getString(1).orEmpty(), c.getLong(2), c.getInt(3) == 1, c.getLong(0))
                    if (Glance.lines(base.copy(nextEvent = e)).any { it.kind == GlanceKind.EVENT }) return e
                }
            }
        } catch (_: SecurityException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        return null
    }
}

@Composable
fun GlanceStrip(settings: AppSettings, layoutRev: Int) {
    if (!settings.isGlanceEnabled().also { layoutRev }) return
    val context = LocalContext.current
    val colors = LocalFleetColors.current
    val withCalendar = settings.isGlanceCalendarEnabled()
    var lines by remember { mutableStateOf<List<GlanceLine>>(emptyList()) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(withCalendar, layoutRev, owner) {
        // Only while home is on screen: nothing reads the strip with the screen off.
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                val input = withContext(Dispatchers.IO) { GlanceSource.read(context, withCalendar) }
                lines = Glance.lines(input)
                delay(60_000)
            }
        }
    }
    if (lines.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        lines.forEachIndexed { i, line ->
            Text(
                line.text,
                color = if (i == 0) colors.onBackground else colors.primary,
                fontSize = if (i == 0) 20.sp else 14.sp,
                fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier.clickable { open(context, line, settings) }.padding(vertical = 2.dp),
            )
        }
    }
}

private fun open(context: Context, line: GlanceLine, settings: AppSettings) {
    val intent =
        when (line.kind) {
            GlanceKind.DATE -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            GlanceKind.ALARM -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            GlanceKind.EVENT ->
                // Re-read so the id matches what is on screen now; open the calendar app if it is gone.
                GlanceSource.read(context, settings.isGlanceCalendarEnabled()).nextEvent?.eventId?.takeIf { it > 0 }?.let {
                    Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, it))
                } ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
            GlanceKind.BATTERY -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        }
    }
}
