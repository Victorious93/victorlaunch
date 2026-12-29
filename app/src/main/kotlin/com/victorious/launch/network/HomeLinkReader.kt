package com.victorious.launch.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.victorious.launch.core.status.HomeLink

/** Reads this phone's default network for the Home "Network" chip. Needs only ACCESS_NETWORK_STATE. */
object HomeLinkReader {
    fun current(context: Context): HomeLink =
        try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val active = cm?.activeNetwork
            from(active?.let { cm.getNetworkCapabilities(it) })
        } catch (_: Exception) {
            HomeLink(connected = false)
        }

    fun from(caps: NetworkCapabilities?): HomeLink {
        if (caps == null) return HomeLink(connected = false)
        val wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val cell = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val eth = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        return HomeLink(
            connected = true,
            wifi = wifi,
            cellular = cell,
            ethernet = eth,
            vpn = vpn,
            validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            other = !(wifi || cell || eth || vpn),
        )
    }

    fun manager(context: Context): ConnectivityManager? = context.getSystemService(ConnectivityManager::class.java)
}
