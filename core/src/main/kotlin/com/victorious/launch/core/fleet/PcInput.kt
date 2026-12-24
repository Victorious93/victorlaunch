package com.victorious.launch.core.fleet

/**
 * "Use this phone as a keyboard and mouse": VictorLaunch only opens Victorious Keyboard's own
 * screen for it (Settings → Tools → USB keyboard and mouse), through the keyboard's public
 * deep link. The keyboard does the input work and asks for anything it needs itself.
 */
object PcInput {
    /** Release build first, then the debug build the fleet feed currently ships. */
    val KEYBOARD_PACKAGES: List<String> = listOf("com.victorious.keyboard", "com.victorious.keyboard.debug")

    /** Declared in Victorious Keyboard's Routes.kt (`@Deeplink("settings/usb-keyboard")`). */
    const val DEEP_LINK = "ui://florisboard/settings/usb-keyboard"

    fun keyboardPackage(installed: Set<String>): String? = KEYBOARD_PACKAGES.firstOrNull { it in installed }

    data class Copy(val title: String, val line1: String, val line2: String)

    fun copy(keyboardInstalled: Boolean): Copy =
        if (keyboardInstalled) {
            Copy("PC keyboard & mouse", "Use this phone to type and point", "Tap to open Victorious Keyboard")
        } else {
            Copy("PC keyboard & mouse", "Needs Victorious Keyboard", "Tap to install it from the fleet")
        }
}
