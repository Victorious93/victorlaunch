package com.victorious.launch.core.status

/**
 * The Home header's "Network" chip. It reports how this phone is connected, from the system's
 * default network (ConnectivityManager), not from the cellular Network Monitor: with airplane mode
 * on and Wi-Fi connected the monitor has no serving cell, which used to read "Network no data".
 */
data class HomeLink(
    /** False when there is no default network at all. */
    val connected: Boolean,
    val wifi: Boolean = false,
    val cellular: Boolean = false,
    val ethernet: Boolean = false,
    val vpn: Boolean = false,
    /** The system checked the connection and it reaches the internet. */
    val validated: Boolean = false,
    /** Some other transport (Bluetooth, USB tethering as a client, Wi-Fi Aware, ...). */
    val other: Boolean = false,
)

enum class HomeLinkTone { GOOD, WARN, NEUTRAL }

data class HomeNetworkChipCopy(val text: String, val tone: HomeLinkTone)

object HomeNetworkChip {
    fun of(link: HomeLink?): HomeNetworkChipCopy {
        if (link == null) return HomeNetworkChipCopy("Network checking…", HomeLinkTone.NEUTRAL)
        if (!link.connected) return HomeNetworkChipCopy("Network offline", HomeLinkTone.NEUTRAL)
        val base =
            when {
                link.wifi -> "Wi-Fi"
                link.ethernet -> "Ethernet"
                link.cellular -> "Mobile"
                link.vpn -> null
                link.other -> "Connected"
                else -> "Connected"
            }
        val name =
            when {
                link.vpn && base != null -> "$base + VPN"
                link.vpn -> "VPN"
                else -> base ?: "Connected"
            }
        return if (link.validated) {
            HomeNetworkChipCopy("Network $name", HomeLinkTone.GOOD)
        } else {
            HomeNetworkChipCopy("Network $name · no internet", HomeLinkTone.WARN)
        }
    }
}
