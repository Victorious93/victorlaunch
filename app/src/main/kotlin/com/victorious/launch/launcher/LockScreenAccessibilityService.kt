package com.victorious.launch.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Opt-in service with two jobs, each run only when you pick that action for a gesture:
 * GLOBAL_ACTION_LOCK_SCREEN and GLOBAL_ACTION_RECENTS. It reads no window content
 * (canRetrieveWindowContent is false) and subscribes to no events.
 */
class LockScreenAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: LockScreenAccessibilityService? = null
            private set

        fun isEnabled(): Boolean = instance != null

        /** Returns false when the service is off or the OS is older than Android 9. */
        fun lock(): Boolean {
            val svc = instance ?: return false
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) return false
            return svc.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }

        /** Opens Recent apps. Returns false when the service is off. */
        fun recents(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_RECENTS) ?: false
    }
}
