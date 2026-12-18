package com.victorious.launch.audio

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.victorious.launch.core.launcher.HeadsetPressCounter
import com.victorious.launch.core.launcher.HomeGesture
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Opt-in accessibility service that watches the headset button (wired and USB headsets send it as
 * a key) for double, triple and long presses. It never consumes the key, so music apps still get
 * play/pause. It reads no screen content. Bluetooth buttons do not arrive as keys and are not seen.
 */
class HeadsetButtonService : AccessibilityService() {
    private val counter = HeadsetPressCounter()
    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        connected.value = true
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HEADSETHOOK && event.keyCode != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) return false
        val now = SystemClock.uptimeMillis()
        lastSeenMs.value = System.currentTimeMillis()
        when (event.action) {
            KeyEvent.ACTION_DOWN -> counter.onDown(now)
            KeyEvent.ACTION_UP -> {
                val r = counter.onUp(now)
                r.gesture?.let { _presses.tryEmit(it) }
                r.deadline?.let { d ->
                    main.postAtTime({ counter.onTimeout(SystemClock.uptimeMillis())?.let { _presses.tryEmit(it) } }, d)
                }
            }
        }
        return false // observe only: never take the button away from the media app
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        connected.value = false
        main.removeCallbacksAndMessages(null)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        connected.value = false
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private val _presses = MutableSharedFlow<HomeGesture>(extraBufferCapacity = 4)
        val presses: SharedFlow<HomeGesture> = _presses.asSharedFlow()

        private val connected = MutableStateFlow(false)
        val enabled: StateFlow<Boolean> = connected.asStateFlow()

        /** Wall-clock time of the last headset key seen, or 0. Shown in settings so it can be checked on a phone. */
        val lastSeenMs = MutableStateFlow(0L)
    }
}
