package com.victorious.launch

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.os.BatteryManager
import com.victorious.launch.battery.BatteryAlerts
import com.victorious.launch.battery.BatteryAlerts.Reading
import com.victorious.launch.prefs.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The low battery alert posts once per discharge, clears on charge and never burns its one alert while notifications are blocked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BatteryAlertsTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val shadowNm get() = shadowOf(app.getSystemService(NotificationManager::class.java))

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AppSettings(app).setBatteryAlertEnabled(true)
        AppSettings(app).setBatteryAlertPct(5)
    }

    @Test
    fun postsOncePerDischargeAndClearsOnCharge() {
        assertFalse(BatteryAlerts.check(app, Reading(6, charging = false)))
        assertTrue(BatteryAlerts.check(app, Reading(5, charging = false)))
        assertEquals(1, shadowNm.allNotifications.size)
        assertFalse(BatteryAlerts.check(app, Reading(4, charging = false)))
        BatteryAlerts.check(app, Reading(4, charging = true))
        assertEquals(0, shadowNm.allNotifications.size)
        assertTrue(BatteryAlerts.check(app, Reading(5, charging = false)))
    }

    @Test
    fun blockedNotificationsStayArmed() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(BatteryAlerts.check(app, Reading(3, charging = false)))
        assertTrue(AppSettings(app).isBatteryAlertArmed())
    }

    @Test
    fun offPostsNothing() {
        AppSettings(app).setBatteryAlertEnabled(false)
        assertFalse(BatteryAlerts.check(app, Reading(2, charging = false)))
        assertEquals(0, shadowNm.allNotifications.size)
    }

    @Test
    fun levelOutsideRangeIsClamped() {
        AppSettings(app).setBatteryAlertPct(40)
        assertEquals(14, AppSettings(app).batteryAlertPct())
        AppSettings(app).setBatteryAlertPct(1)
        assertEquals(2, AppSettings(app).batteryAlertPct())
    }

    @Test
    fun readsTheBatteryBroadcast() {
        val unplugged =
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_LEVEL, 3)
                .putExtra(BatteryManager.EXTRA_SCALE, 100)
                .putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_DISCHARGING)
        assertEquals(Reading(3, charging = false), BatteryAlerts.fromIntent(unplugged))
        val plugged = Intent(unplugged).putExtra(BatteryManager.EXTRA_PLUGGED, BatteryManager.BATTERY_PLUGGED_USB)
        assertEquals(Reading(3, charging = true), BatteryAlerts.fromIntent(plugged))
        assertEquals(Reading(null, charging = false), BatteryAlerts.fromIntent(null))
    }
}
