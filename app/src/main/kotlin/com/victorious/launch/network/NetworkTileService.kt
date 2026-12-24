package com.victorious.launch.network

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.victorious.launch.VictorLaunchApp
import com.victorious.launch.launcher.HomeActivity
import com.victorious.launch.launcher.LauncherIntents

/**
 * Quick Settings tile that turns Network Monitor on or off. It never asks for a permission
 * itself: without phone and location access a tap opens Network Monitor instead.
 */
class NetworkTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = VictorLaunchApp.instance
        val enabled = app.settings.isNetworkMonitorEnabled()
        when (NetworkTile.onTap(enabled, hasPhonePermission(this), hasLocationPermission(this))) {
            NetworkTile.Tap.TURN_OFF -> {
                app.settings.setNetworkMonitorEnabled(false)
                app.network.stop()
            }
            NetworkTile.Tap.TURN_ON -> {
                app.settings.setNetworkMonitorEnabled(true)
                app.network.refresh()
            }
            NetworkTile.Tap.OPEN_SCREEN -> openScreen()
        }
        refreshTile()
    }

    private fun openScreen() {
        val intent =
            Intent(this, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(LauncherIntents.EXTRA_OPEN, LauncherIntents.NETWORK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 901, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val app = VictorLaunchApp.instance
        val enabled = app.settings.isNetworkMonitorEnabled()
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = NetworkTile.subtitle(enabled, app.network.latestSample())
        tile.updateTile()
    }
}
