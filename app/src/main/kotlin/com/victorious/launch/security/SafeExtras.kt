package com.victorious.launch.security

import android.content.Intent
import android.os.Bundle

/**
 * Reads one string from a Bundle or Intent that another app built. Before Android 13 the first
 * read unparcels the whole Bundle, and a value of a class VictorLaunch doesn't have throws
 * (BadParcelableException and friends). On the home screen's main thread that would crash the
 * launcher, so an unreadable Bundle reads as "no value" instead.
 */
object SafeExtras {
    fun string(bundle: Bundle?, key: String): String? =
        try {
            bundle?.getString(key)
        } catch (_: RuntimeException) {
            null
        }

    fun string(intent: Intent?, key: String): String? =
        try {
            intent?.getStringExtra(key)
        } catch (_: RuntimeException) {
            null
        }
}
