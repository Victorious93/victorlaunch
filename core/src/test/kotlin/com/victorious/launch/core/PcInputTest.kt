package com.victorious.launch.core

import com.victorious.launch.core.fleet.PcInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PcInputTest {
    @Test
    fun picksTheInstalledKeyboardReleaseFirst() {
        assertEquals("com.victorious.keyboard", PcInput.keyboardPackage(setOf("com.victorious.keyboard", "com.victorious.keyboard.debug")))
        assertEquals("com.victorious.keyboard.debug", PcInput.keyboardPackage(setOf("com.victorious.keyboard.debug")))
        assertNull(PcInput.keyboardPackage(setOf("com.other")))
    }

    @Test
    fun widgetTextSaysWhatATapDoes() {
        assertEquals("Tap to open Victorious Keyboard", PcInput.copy(true).line2)
        assertEquals("Needs Victorious Keyboard", PcInput.copy(false).line1)
        assertEquals("ui://florisboard/settings/usb-keyboard", PcInput.DEEP_LINK)
    }

    @Test
    fun opensBluetoothOnlyWhenTheKeyboardDeclaresIt() {
        assertEquals("ui://florisboard/settings/bluetooth-keyboard", PcInput.deepLink(bluetooth = true))
        assertEquals("ui://florisboard/settings/usb-keyboard", PcInput.deepLink(bluetooth = false))
        assertEquals("com.victorious.keyboard.feature.BLUETOOTH_HID", PcInput.BLUETOOTH_FEATURE_FLAG)
    }
}
