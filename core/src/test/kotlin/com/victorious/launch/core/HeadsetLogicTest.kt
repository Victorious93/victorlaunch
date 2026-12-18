package com.victorious.launch.core

import com.victorious.launch.core.launcher.GestureAction
import com.victorious.launch.core.launcher.GestureBinding
import com.victorious.launch.core.launcher.GestureMap
import com.victorious.launch.core.launcher.HeadsetLogic
import com.victorious.launch.core.launcher.HeadsetPort
import com.victorious.launch.core.launcher.HeadsetPortInfo
import com.victorious.launch.core.launcher.HeadsetStatus
import com.victorious.launch.core.launcher.HomeGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeadsetLogicTest {
    @Test
    fun noPortsIsNotConnected() = assertEquals(HeadsetStatus.NONE, HeadsetLogic.classify(emptyList()))

    @Test
    fun wiredHeadsetHasMicHeadphonesDoNot() {
        assertTrue(HeadsetLogic.classify(listOf(HeadsetPortInfo(HeadsetPort.WIRED_HEADSET, false, true))).hasMic)
        val hp = HeadsetLogic.classify(listOf(HeadsetPortInfo(HeadsetPort.WIRED_HEADPHONES, false, true)))
        assertTrue(hp.connected)
        assertFalse(hp.hasMic)
    }

    @Test
    fun bluetoothNeedsScoInputForMic() {
        val music = listOf(HeadsetPortInfo(HeadsetPort.BLUETOOTH_A2DP, false, true))
        assertFalse(HeadsetLogic.classify(music).hasMic)
        assertTrue(HeadsetLogic.classify(music + HeadsetPortInfo(HeadsetPort.BLUETOOTH_SCO, true, false)).hasMic)
    }

    @Test
    fun wiredIsPrimaryOverBluetooth() {
        val s =
            HeadsetLogic.classify(
                listOf(HeadsetPortInfo(HeadsetPort.BLUETOOTH_A2DP, false, true), HeadsetPortInfo(HeadsetPort.WIRED_HEADPHONES, false, true)),
            )
        assertEquals(HeadsetPort.WIRED_HEADPHONES, s.port)
    }

    @Test
    fun transitionsOnlyOnEdges() {
        val on = HeadsetStatus(true, true, HeadsetPort.WIRED_HEADSET)
        assertEquals(HomeGesture.HEADSET_CONNECTED, HeadsetLogic.transition(HeadsetStatus.NONE, on))
        assertEquals(HomeGesture.HEADSET_DISCONNECTED, HeadsetLogic.transition(on, HeadsetStatus.NONE))
        assertNull(HeadsetLogic.transition(on, on.copy(hasMic = false)))
    }

    @Test
    fun micRoutePrefersWiredThenBluetooth() {
        assertEquals(1, HeadsetLogic.pickMicRoute(listOf(HeadsetPort.BLUETOOTH_SCO, HeadsetPort.WIRED_HEADSET)))
        assertEquals(1, HeadsetLogic.pickMicRoute(listOf(null, HeadsetPort.BLUETOOTH_SCO)))
        assertNull(HeadsetLogic.pickMicRoute(listOf(null, HeadsetPort.BLUETOOTH_A2DP)))
    }

    @Test
    fun headsetTriggersDefaultToNothingAndRoundTrip() {
        GestureMap.HEADSET_TRIGGERS.forEach { assertEquals(GestureAction.NOOP, GestureMap.resolve(it, emptyMap()).action) }
        val b = mapOf(HomeGesture.HEADSET_CONNECTED to GestureBinding(GestureAction.LAUNCH_APP, "com.spotify.music"))
        assertEquals(b, GestureMap.decode(GestureMap.encode(b)))
        assertFalse(HomeGesture.HEADSET_CONNECTED in GestureMap.ASSIGNABLE)
    }

    @Test
    fun triggerActionsAndHomeRule() {
        assertTrue(GestureAction.LAUNCH_APP in GestureMap.actionsFor(HomeGesture.HEADSET_CONNECTED))
        assertFalse(GestureAction.OPEN_FLEET_TRAY in GestureMap.actionsFor(HomeGesture.HEADSET_CONNECTED))
        assertEquals(GestureMap.USER_ACTIONS, GestureMap.actionsFor(HomeGesture.SWIPE_UP))
        assertFalse(GestureMap.needsHomeInFront(GestureAction.EXPAND_NOTIFICATIONS))
        assertFalse(GestureMap.needsHomeInFront(GestureAction.LOCK_SCREEN))
        assertTrue(GestureMap.needsHomeInFront(GestureAction.OPEN_DRAWER))
        assertTrue(GestureMap.needsHomeInFront(GestureAction.LAUNCH_APP))
    }
}
