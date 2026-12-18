package com.victorious.launch.core.launcher

/**
 * Headset ports, mapped in :app from AudioDeviceInfo types. Kept free of Android types
 * so the logic below is unit-tested on the JVM. Order is priority: wired wins over Bluetooth.
 */
enum class HeadsetPort(val carriesMicAsSource: Boolean) {
    WIRED_HEADSET(true),
    WIRED_HEADPHONES(false),
    USB_HEADSET(true),
    BLE_HEADSET(true),
    BLUETOOTH_SCO(true),
    BLUETOOTH_A2DP(false),
}

data class HeadsetPortInfo(val port: HeadsetPort, val isSource: Boolean, val isSink: Boolean)

data class HeadsetStatus(val connected: Boolean, val hasMic: Boolean = false, val port: HeadsetPort? = null) {
    companion object {
        val NONE = HeadsetStatus(false)
    }
}

object HeadsetLogic {
    fun classify(ports: List<HeadsetPortInfo>): HeadsetStatus {
        if (ports.isEmpty()) return HeadsetStatus.NONE
        val primary = ports.minBy { it.port.ordinal }.port
        // A wired *headset* (4-pole jack) has a mic by definition; other ports need an input listed.
        val hasMic = ports.any { (it.isSource && it.port.carriesMicAsSource) || (it.isSink && it.port == HeadsetPort.WIRED_HEADSET) }
        return HeadsetStatus(true, hasMic, primary)
    }

    /** The trigger for a change from [prev] to [next], or null when nothing changed. */
    fun transition(prev: HeadsetStatus, next: HeadsetStatus): HomeGesture? = when {
        !prev.connected && next.connected -> HomeGesture.HEADSET_CONNECTED
        prev.connected && !next.connected -> HomeGesture.HEADSET_DISCONNECTED
        else -> null
    }

    private val MIC_PREFERENCE =
        listOf(HeadsetPort.WIRED_HEADSET, HeadsetPort.USB_HEADSET, HeadsetPort.BLE_HEADSET, HeadsetPort.BLUETOOTH_SCO)

    /** Index of the port to use as the voice-capture route, or null to keep the phone mic. */
    fun pickMicRoute(ports: List<HeadsetPort?>): Int? {
        for (p in MIC_PREFERENCE) {
            val i = ports.indexOf(p)
            if (i >= 0) return i
        }
        return null
    }
}
