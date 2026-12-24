package com.victorious.launch.network

/** What a tap on the Network Monitor Quick Settings tile does. */
object NetworkTile {
    enum class Tap { TURN_OFF, TURN_ON, OPEN_SCREEN }

    /**
     * On turns off. Off turns on only when phone and location access are already granted;
     * otherwise the tap opens Network Monitor, where Android asks for them with the usual notice.
     */
    fun onTap(enabled: Boolean, phonePermission: Boolean, locationPermission: Boolean): Tap =
        when {
            enabled -> Tap.TURN_OFF
            phonePermission && locationPermission -> Tap.TURN_ON
            else -> Tap.OPEN_SCREEN
        }

    fun subtitle(enabled: Boolean, sample: NetworkSample?): String =
        when {
            !enabled -> "Off"
            sample == null -> "Waiting"
            else -> NetworkWidgetCopy.ratLabel(sample.rat)
        }
}
