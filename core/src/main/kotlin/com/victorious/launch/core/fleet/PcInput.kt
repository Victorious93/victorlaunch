package com.victorious.launch.core.fleet

/**
 * "Use this phone as a keyboard and mouse": VictorLaunch only opens Victorious Keyboard's own
 * screen for it, through the keyboard's public deep link. A keyboard that declares the Bluetooth
 * feature flag gets its Bluetooth screen (no root, no cable); an older one gets the USB screen.
 * The keyboard does the input work and asks for anything it needs itself.
 */
object PcInput {
    /** Release build first, then the debug build the fleet feed currently ships. */
    val KEYBOARD_PACKAGES: List<String> = listOf("com.victorious.keyboard", "com.victorious.keyboard.debug")

    /** Declared in Victorious Keyboard's Routes.kt (`@Deeplink("settings/usb-keyboard")`). */
    const val DEEP_LINK = "ui://florisboard/settings/usb-keyboard"

    /** Declared in Victorious Keyboard's Routes.kt (`@Deeplink("settings/bluetooth-keyboard")`). */
    const val BLUETOOTH_DEEP_LINK = "ui://florisboard/settings/bluetooth-keyboard"

    /** Boolean `<meta-data>` in Victorious Keyboard's manifest, present once its Bluetooth mode exists. */
    const val BLUETOOTH_FEATURE_FLAG = "com.victorious.keyboard.feature.BLUETOOTH_HID"

    /** The Bluetooth screen when the installed keyboard says it has one, otherwise the USB screen. */
    fun deepLink(bluetooth: Boolean): String = if (bluetooth) BLUETOOTH_DEEP_LINK else DEEP_LINK

    fun keyboardPackage(installed: Set<String>): String? = KEYBOARD_PACKAGES.firstOrNull { it in installed }

    data class Copy(val title: String, val line1: String, val line2: String)

    fun copy(keyboardInstalled: Boolean): Copy =
        if (keyboardInstalled) {
            Copy("PC keyboard & mouse", "Use this phone to type and point", "Tap to open Victorious Keyboard")
        } else {
            Copy("PC keyboard & mouse", "Needs Victorious Keyboard", "Tap to install it from the fleet")
        }
}
