package com.victorious.launch.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.victorious.launch.core.launcher.HeadsetLogic
import com.victorious.launch.core.launcher.HeadsetPort
import com.victorious.launch.core.launcher.HeadsetPortInfo
import com.victorious.launch.core.launcher.HeadsetStatus
import com.victorious.launch.core.launcher.HomeGesture
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wired, USB and Bluetooth headset watcher (AudioDeviceCallback, no permission).
 * Emits HEADSET_CONNECTED / HEADSET_DISCONNECTED triggers on edges only; the first callback
 * after [start] sets the baseline, so a headset already plugged in is not "just connected".
 */
object HeadsetWatcher {
    private val _status = MutableStateFlow(HeadsetStatus.NONE)
    val status: StateFlow<HeadsetStatus> = _status.asStateFlow()

    private val _triggers = MutableSharedFlow<HomeGesture>(extraBufferCapacity = 4)
    val triggers: SharedFlow<HomeGesture> = _triggers.asSharedFlow()

    private var audio: AudioManager? = null
    private var users = 0
    private var primed = false

    private val callback =
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
        }

    /** Maps an AudioDeviceInfo type to a headset port, or null for speakers, built-in mics, HDMI and so on. */
    fun portOf(type: Int): HeadsetPort? =
        when (type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> HeadsetPort.WIRED_HEADSET
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> HeadsetPort.WIRED_HEADPHONES
            AudioDeviceInfo.TYPE_USB_HEADSET -> HeadsetPort.USB_HEADSET
            AudioDeviceInfo.TYPE_BLE_HEADSET -> HeadsetPort.BLE_HEADSET
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> HeadsetPort.BLUETOOTH_SCO
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> HeadsetPort.BLUETOOTH_A2DP
            else -> null
        }

    @Synchronized
    fun start(context: Context) {
        users++
        if (audio != null) return
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio = am
        primed = false
        am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        refresh()
    }

    @Synchronized
    fun stop() {
        if (users > 0) users--
        if (users > 0) return
        audio?.unregisterAudioDeviceCallback(callback)
        audio = null
        _status.value = HeadsetStatus.NONE
    }

    private fun refresh() {
        val am = audio ?: return
        val ports =
            am.getDevices(AudioManager.GET_DEVICES_ALL).mapNotNull { d ->
                portOf(d.type)?.let { HeadsetPortInfo(it, d.isSource, d.isSink) }
            }
        val next = HeadsetLogic.classify(ports)
        val prev = _status.value
        _status.value = next
        if (!primed) {
            primed = true
            return
        }
        HeadsetLogic.transition(prev, next)?.let { _triggers.tryEmit(it) }
    }
}
